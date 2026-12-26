#!/usr/bin/env bash
set -euo pipefail
ndk=$ANDROID_NDK_ROOT
export PATH="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=aarch64-linux-android26-clang
export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER=x86_64-linux-android26-clang
export RUSTFLAGS='-C link-arg=-Wl,-z,max-page-size=16384'
rustup target add aarch64-linux-android x86_64-linux-android
for arch in aarch64 x86_64; do
  abi=${arch/aarch64/arm64-v8a}
  target=$arch-linux-android
  cargo build --manifest-path core/Cargo.toml --release --target "$target" --locked
  install -D "core/target/$target/release/libyisi.so" "native/jniLibs/$abi/libyisi.so"
done
