use std::collections::HashSet;

const PASS: i32 = -1;
const MAX: usize = 19 * 19;

struct Board {
    n: usize,
    cells: Vec<u8>,
}

impl Board {
    fn adjacent(&self, p: usize) -> impl Iterator<Item = usize> {
        let n = self.n;
        [p.wrapping_sub(n), p + n, p.wrapping_sub(1), p + 1]
            .into_iter()
            .filter(move |&q| q < n * n && (p / n == q / n || p % n == q % n))
    }

    // For a chain count distinct liberties; for empty regions collect the bordering colors.
    fn region(&self, p: usize) -> (Vec<usize>, i32, u8) {
        let mut points = vec![p];
        let mut seen = [false; MAX];
        seen[p] = true;
        let (mut i, mut liberties, mut border) = (0, 0, 0);
        while i < points.len() {
            for q in self.adjacent(points[i]) {
                if seen[q] {
                    continue;
                }
                seen[q] = true;
                if self.cells[q] == self.cells[p] {
                    points.push(q);
                } else if self.cells[q] == 0 {
                    liberties += 1;
                } else {
                    border |= self.cells[q];
                }
            }
            i += 1;
        }
        (points, liberties, border)
    }

    fn area(&self) -> Vec<u8> {
        let mut owners = self.cells.clone();
        let mut seen = [false; MAX];
        for p in 0..self.cells.len() {
            if self.cells[p] != 0 || seen[p] {
                continue;
            }
            let (points, _, border) = self.region(p);
            for q in points {
                seen[q] = true;
                owners[q] = if border == 3 { 0 } else { border };
            }
        }
        owners
    }
}

#[derive(Debug, PartialEq)]
#[repr(i32)]
pub enum Illegal {
    Invalid = -1,
    Occupied = -2,
    Suicide = -3,
    Repetition = -4,
    Finished = -5,
}

pub fn replay(n: usize, moves: &[i32], dead: &[i32]) -> Result<Vec<i32>, Illegal> {
    if !matches!(n, 9 | 13 | 19) {
        return Err(Illegal::Invalid);
    }
    let mut board = Board { n, cells: vec![0; n * n] };
    let mut history = HashSet::from([board.cells.clone()]);
    let mut captures = [0, 0];
    let (mut passes, mut liberties, mut atari) = (0, 0, 0);
    for (i, &point) in moves.iter().enumerate() {
        if passes == 2 {
            return Err(Illegal::Finished);
        }
        if point == PASS {
            passes += 1;
            liberties = 0;
            atari = 0;
            continue;
        }
        passes = 0;
        let p = point as usize;
        if p >= n * n {
            return Err(Illegal::Invalid);
        }
        if board.cells[p] != 0 {
            return Err(Illegal::Occupied);
        }
        let color = 1 + (i % 2) as u8;
        board.cells[p] = color;
        for q in board.adjacent(p) {
            if board.cells[q] == 3 - color {
                let (chain, air, _) = board.region(q);
                if air == 0 {
                    captures[i % 2] += chain.len() as i32;
                    for s in chain {
                        board.cells[s] = 0;
                    }
                }
            }
        }
        liberties = board.region(p).1;
        if liberties == 0 {
            return Err(Illegal::Suicide);
        }
        if !history.insert(board.cells.clone()) {
            return Err(Illegal::Repetition);
        }
        if i + 1 == moves.len() {
            let mut counted = [false; MAX];
            for q in board.adjacent(p) {
                if board.cells[q] == 3 - color && !counted[q] {
                    let (chain, air, _) = board.region(q);
                    if air == 1 {
                        atari += chain.len() as i32;
                        for s in chain {
                            counted[s] = true;
                        }
                    }
                }
            }
        }
    }
    let mut chains = vec![-1; n * n];
    for p in 0..n * n {
        if board.cells[p] != 0 && chains[p] < 0 {
            for q in board.region(p).0 {
                chains[q] = p as i32;
            }
        }
    }
    let mut output = vec![captures[0], captures[1], liberties, atari, passes, 0, 0];
    output.extend(board.cells.iter().map(|&c| c as i32));
    for &p in dead {
        let id = *chains.get(p as usize).ok_or(Illegal::Invalid)?;
        if id < 0 {
            return Err(Illegal::Invalid);
        }
        for (q, &chain) in chains.iter().enumerate() {
            if chain == id {
                board.cells[q] = 0;
            }
        }
    }
    for owner in board.area() {
        if owner != 0 {
            output[4 + owner as usize] += 1;
        }
        output.push(owner as i32);
    }
    output.extend(chains);
    Ok(output)
}

#[cfg(target_os = "android")]
mod android {
    use jni::{objects::{JIntArray, JObject}, sys::jintArray, JNIEnv};

    #[no_mangle]
    pub extern "system" fn Java_io_github_navy2016_yisi_Rules_position(
        env: JNIEnv, _this: JObject, n: i32, moves: JIntArray, dead: JIntArray,
    ) -> jintArray {
        let run = || -> jni::errors::Result<jintArray> {
            let read = |a: &JIntArray| -> jni::errors::Result<Vec<i32>> {
                let mut data = vec![0; env.get_array_length(a)? as usize];
                env.get_int_array_region(a, 0, &mut data)?;
                Ok(data)
            };
            let data = super::replay(n as usize, &read(&moves)?, &read(&dead)?)
                .unwrap_or_else(|e| vec![e as i32]);
            let result = env.new_int_array(data.len() as i32)?;
            env.set_int_array_region(&result, 0, &data)?;
            Ok(result.into_raw())
        };
        run().unwrap_or(std::ptr::null_mut())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sizes_and_edges() {
        for n in [9, 13, 19] {
            let last = (n * n - 1) as i32;
            assert_eq!(replay(n, &[last], &[]).unwrap()[2], 2);
            assert_eq!(replay(n, &[last + 1], &[]), Err(Illegal::Invalid));
            assert_eq!(replay(n, &[-2], &[]), Err(Illegal::Invalid));
        }
        assert_eq!(replay(8, &[], &[]), Err(Illegal::Invalid));
    }

    #[test]
    fn captures_connected_stones_and_restores_on_undo() {
        let line = [2, 0, 9, 1, 10];
        let pos = replay(9, &line, &[]).unwrap();
        assert_eq!(pos[0], 2);
        assert_eq!(&pos[7..10], &[0, 0, 1]);
        assert_eq!(&replay(9, &line[..4], &[]).unwrap()[7..9], &[2, 2]);
    }

    #[test]
    fn suicide_occupation_and_atari() {
        assert_eq!(replay(9, &[1, 1], &[]), Err(Illegal::Occupied));
        assert_eq!(replay(9, &[1, 80, 9, 0], &[]), Err(Illegal::Suicide));
        assert_eq!(replay(9, &[0, 1], &[]).unwrap()[3], 1);
    }

    #[test]
    fn ko_requires_a_threat() {
        let mut line = vec![1, 2, 9, 12, 19, 20, 80, 10, 11];
        assert_eq!(replay(9, &line, &[]).unwrap()[0], 1);
        line.push(10);
        assert_eq!(replay(9, &line, &[]), Err(Illegal::Repetition));
        line.pop();
        line.extend([50, 51, 10]);
        assert_eq!(replay(9, &line, &[]).unwrap()[1], 1);
    }

    #[test]
    fn passes_dead_chain_and_neutral_area() {
        let line = [1, 80, 9, 79, PASS, PASS];
        let live = replay(9, &line, &[]).unwrap();
        assert_eq!(&live[4..7], &[2, 3, 2]);
        assert_eq!(&replay(9, &line, &[80]).unwrap()[5..7], &[81, 0]);
        assert_eq!(replay(9, &[PASS, PASS, 1], &[]), Err(Illegal::Finished));
        assert_eq!(replay(9, &[], &[0]), Err(Illegal::Invalid));
    }

    #[test]
    fn mutual_liberties_stay_neutral() {
        let board = Board { n: 3, cells: vec![1, 0, 2, 1, 1, 2, 1, 0, 2] };
        assert_eq!(board.region(0).1, 2);
        assert_eq!(board.region(2).1, 2);
        assert_eq!(board.area(), board.cells);
    }
}
