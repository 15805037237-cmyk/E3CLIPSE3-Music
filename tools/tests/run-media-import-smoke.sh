#!/usr/bin/env bash
# Run on Linux x64 with Java 25 and a system FFmpeg for generating test fixtures.
# Arguments: built mod JAR and a directory with Fabric Loader, ASM, Gson and SLF4J API JARs.
set -euo pipefail
if (( $# != 2 )); then
    printf '用法：bash %s 模组.jar 测试依赖目录\n' "$0" >&2
    exit 2
fi
jar=$(realpath -e -- "$1")
deps=$(realpath -e -- "$2")
root=$(realpath -- "$(dirname -- "${BASH_SOURCE[0]}")/../..")
if [[ -n ${JAVA_HOME:-} ]]; then
    java=$(realpath -e -- "$JAVA_HOME/bin/java")
else
    java=$(realpath -e -- "$(command -v java)")
fi
javac=$(dirname -- "$java")/javac
ffmpeg=$(command -v ffmpeg)
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
fixtures="$work/导入 样本"
game="$work/隔离 游戏"
mkdir -p "$game" "$work/classes" "$fixtures/视频 子目录"

# The host executable creates fixtures only and is not visible to the mod during import.
"$ffmpeg" -hide_banner -loglevel error -f lavfi -i color=c=orange:s=216x128 \
    -frames:v 1 -threads:v 1 "$fixtures/示例.png"
"$ffmpeg" -hide_banner -loglevel error -f lavfi -i sine=frequency=440:duration=1.2 \
    -metadata title=示例歌曲 -metadata artist=自动测试 -metadata album=测试专辑 \
    -c:a libmp3lame "$fixtures/示例.mp3"
"$ffmpeg" -hide_banner -loglevel error -f lavfi -i sine=frequency=660:duration=1.2 \
    -i "$fixtures/示例.png" -map 0:a -map 1:v -c:a libmp3lame -c:v copy \
    -disposition:v attached_pic -metadata title=内嵌封面 "$fixtures/封面曲目.mp3"
"$ffmpeg" -hide_banner -loglevel error -f lavfi -i color=c=blue:s=160x90:r=10 \
    -f lavfi -i sine=frequency=515:duration=1.2 -shortest \
    -c:v libx264 -pix_fmt yuv420p -c:a aac -movflags +faststart "$fixtures/视频 子目录/视频样本.mp4"
printf 'broken sample\n' > "$fixtures/坏文件.mp3"
printf '[00:00.10]测试歌词\n' > "$fixtures/示例.lrc"

cp="$jar:$deps/*"
package=cn.blockforge.generated.fabricfabricmp4mcfab
"$javac" -encoding UTF-8 -cp "$cp" -d "$work/classes" \
    "$root/tools/tests/${package//./\/}/MediaImportSmoke.java"
(
    cd -- "$game"
    PATH="$work/no-system-tools" "$java" -Djava.awt.headless=true -cp "$work/classes:$cp" \
        "$package.MediaImportSmoke" "$fixtures"
)
