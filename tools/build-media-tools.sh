#!/usr/bin/env bash
# Rebuild the standalone LGPL FFmpeg tools embedded in the client mod.
set -euo pipefail
script=$(realpath "${BASH_SOURCE[0]}")
script_dir=$(dirname -- "$script")
ff=ffmpeg-8.1.1
zl=zlib-1.3.2
if [[ -f $script_dir/$ff.tar.xz && -f $script_dir/$zl.tar.gz ]]; then
    work=$PWD/build/media-native
    out=$PWD/native
else
    root=$(realpath "$script_dir/..")
    work=$root/build/media-native
    out=$root/src/main/resources/custommusic/native
fi
mkdir -p "$work" "$out/source"
fetch() {
    local url=$1 dest=$2 hash=$3
    if [[ ! -f $dest ]]; then
        curl --fail --location --silent --show-error --retry 2 "$url" -o "$dest.part"
        mv "$dest.part" "$dest"
    fi
    printf '%s  %s\n' "$hash" "$dest" | sha256sum -c -
}
for archive in "$ff.tar.xz" "$zl.tar.gz"; do
    if [[ ! -f $work/$archive ]]; then
        if [[ -f $script_dir/$archive ]]; then cp "$script_dir/$archive" "$work/$archive"
        elif [[ -f $out/source/$archive ]]; then cp "$out/source/$archive" "$work/$archive"; fi
    fi
done
fetch "https://ffmpeg.org/releases/$ff.tar.xz" "$work/$ff.tar.xz" b6863adde98898f42602017462871b5f6333e65aec803fdd7a6308639c52edf3
fetch "https://zlib.net/fossils/$zl.tar.gz" "$work/$zl.tar.gz" bb329a0a2cd0274d05519d61c667c062e06990d72e125ee2dfa8de64f0119d16
for archive in "$work/$ff.tar.xz" "$work/$zl.tar.gz"; do tar -xf "$archive" -C "$work"; done
cp "$work/$ff.tar.xz" "$work/$zl.tar.gz" "$script" "$work/$ff/COPYING.LGPLv2.1" "$out/source/"
if [[ -n ${ZIG:-} ]]; then
    zig=$(realpath "$ZIG")
else
    fetch https://ziglang.org/download/0.15.2/zig-x86_64-linux-0.15.2.tar.xz "$work/zig.tar.xz" 02aa270f183da276e5b5920b1dac44a63f1a49e55050ebde3aecc9eb82f93239
    tar -xf "$work/zig.tar.xz" -C "$work"
    zig=$work/zig-x86_64-linux-0.15.2/zig
fi
[[ $("$zig" version) == 0.15.2 ]] || { printf 'Zig 0.15.2 is required\n' >&2; exit 1; }
export ZIG_GLOBAL_CACHE_DIR=$work/zig-cache
export ZIG_LOCAL_CACHE_DIR=$work/zig-local
platforms=(linux-x86_64 linux-aarch64 windows-x86_64)
if (( $# )); then platforms=("$@"); fi
for platform in "${platforms[@]}"; do (
    case "$platform" in
        linux-x86_64) target=x86_64-linux-musl; os=linux; arch=x86_64; ext= ;;
        linux-aarch64) target=aarch64-linux-musl; os=linux; arch=aarch64; ext= ;;
        windows-x86_64) target=x86_64-windows-gnu; os=mingw32; arch=x86_64; ext=.exe ;;
        *) printf 'Unknown platform: %s\n' "$platform" >&2; exit 1 ;;
    esac
    dir=$work/$platform
    mkdir -p "$dir" "$out/$platform"
    cd "$dir"
    cc="$zig cc -target $target"
    ar="$zig ar"
    mkdir -p zlib ffmpeg
    cp -r "$work/$zl/." zlib/
    (
        cd zlib
        CC="$cc" AR="$ar" RANLIB="$zig ranlib" ./configure --static
        make -j"${MEDIA_JOBS:-8}" libz.a
    )
    cd ffmpeg
    extra=(--extra-ldflags=-s)
    if [[ $os = linux ]]; then
        extra+=(--extra-ldflags=-static --disable-debug)
    else
        # Avoid FFmpeg's GNU ld-only --pic-executable workaround with Zig's PE linker.
        extra+=(--enable-debug=1)
    fi
    "$work/$ff/configure" --enable-cross-compile --target-os="$os" --arch="$arch" \
        --cc="$cc" --ar="$ar" --ranlib="$zig ranlib" --nm=nm --disable-stripping \
        --disable-autodetect --disable-doc --disable-network --disable-avdevice --disable-ffplay \
        --disable-asm --disable-everything --enable-zlib \
        --extra-cflags="-I$dir/zlib" --extra-ldflags="-L$dir/zlib" "${extra[@]}" \
        --enable-protocol=file,pipe \
        --enable-demuxer=aac,aiff,amr,ape,asf,avi,flac,flv,matroska,mov,mp3,mpegps,mpegts,ogg,wav,image2,png_pipe,jpeg_pipe,webp_pipe,gif \
        --enable-muxer=ogg,image2 \
        --enable-parser=aac,flac,opus,vorbis,mpegaudio,mjpeg,png,vp8,vp9,h264,hevc,av1 \
        --enable-decoder=aac,aac_latm,ac3,eac3,alac,amrnb,amrwb,ape,flac,mp2,mp3,mp3float,opus,speex,vorbis,wmalossless,wmapro,wmav1,wmav2,wavpack,adpcm_ima_wav,adpcm_ms,pcm_s8,pcm_u8,pcm_s16be,pcm_s16le,pcm_s24be,pcm_s24le,pcm_s32be,pcm_s32le,pcm_f32be,pcm_f32le,pcm_f64be,pcm_f64le,pcm_alaw,pcm_mulaw,mjpeg,png,webp,gif \
        --enable-encoder=vorbis,png --enable-filter=aresample,scale,crop,setsar,aformat,format,anull,null,trim,atrim,transpose,hflip,vflip,rotate \
        --enable-bsf=extract_extradata,vp9_superframe_split
    make -j"${MEDIA_JOBS:-8}" ffmpeg"$ext" ffprobe"$ext"
    for bin in ffmpeg ffprobe; do
        gzip -n -9 -c "$bin$ext" > "$out/$platform/$bin$ext.gz.part"
        mv "$out/$platform/$bin$ext.gz.part" "$out/$platform/$bin$ext.gz"
    done
); done
