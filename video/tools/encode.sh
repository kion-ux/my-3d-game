#!/bin/bash
# Edit: title card, captioned scenes with crossfades, end card -> preview.mp4 (1280x720, 30 fps, H.264)
set -e
cd "$(dirname "$0")"
FONT=/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf
X=0.4    # crossfade seconds
mkdir -p seg
cap() { # scene caption-title caption-sub -> seg/<scene>.mp4
  local s=$1 t=$2 u=$3
  ffmpeg -loglevel error -y -framerate 30 -i frames/$s/%04d.jpg -vf "\
drawbox=x=0:y=ih-150:w=iw:h=150:color=black@0.35:t=fill:enable='between(t,0.3,3.2)',\
drawtext=fontfile=$FONT:text='$t':fontsize=46:fontcolor=white:x=60:y=h-128:alpha='if(lt(t,0.3),0,if(lt(t,0.7),(t-0.3)/0.4,if(lt(t,2.8),1,if(lt(t,3.2),(3.2-t)/0.4,0))))':shadowcolor=black@0.7:shadowx=2:shadowy=2,\
drawtext=fontfile=$FONT:text='$u':fontsize=28:fontcolor=0xf2c46d:x=62:y=h-66:alpha='if(lt(t,0.4),0,if(lt(t,0.8),(t-0.4)/0.4,if(lt(t,2.8),1,if(lt(t,3.2),(3.2-t)/0.4,0))))':shadowcolor=black@0.7:shadowx=2:shadowy=2,\
format=yuv420p" -c:v libx264 -preset slow -crf 18 seg/$s.mp4
}
cap village 'すべてが壊せる魔法の村' '建物も木も地形も、物理で崩れる'
cap rival   '断弧 ― 人も切り落とす' '腕を、胴を。切った場所で本当に分かれる'
cap fireball '火球 ― 家ごと吹き飛ばす' '壁は砕け、木材は燃え広がる'
cap rift    '断弧 ― 建物を両断' '刃の通った面で、どこでも切れる'
cap meteor  '隕星 ― 奥義' '空が燃え、村の一角が消し飛ぶ'
# title card: blurred, darkened first village frame behind the logo
ffmpeg -loglevel error -y -loop 1 -t 3 -framerate 30 -i frames/village/0000.jpg -vf "\
boxblur=12:2,eq=brightness=-0.25:saturation=0.8,\
drawtext=fontfile=$FONT:text='MAGIA FRACTA':fontsize=96:fontcolor=white:x=(w-tw)/2:y=h/2-110:alpha='min(1,t/0.8)':shadowcolor=0xff8a3d@0.6:shadowx=0:shadowy=0:borderw=2:bordercolor=0xf2c46d@0.5,\
drawtext=fontfile=$FONT:text='マギア・フラクタ':fontsize=40:fontcolor=0xf2c46d:x=(w-tw)/2:y=h/2+10:alpha='max(0,min(1,(t-0.5)/0.8))',\
drawtext=fontfile=$FONT:text='Meta Quest 3 / 3S 向け 物理魔法VR':fontsize=28:fontcolor=white@0.85:x=(w-tw)/2:y=h/2+80:alpha='max(0,min(1,(t-1.0)/0.8))',\
fade=t=in:st=0:d=0.5,format=yuv420p" -c:v libx264 -preset slow -crf 18 seg/title.mp4
# end card: last meteor frame, darkened, with the feature list
LAST=$(ls frames/meteor | tail -1)
ffmpeg -loglevel error -y -loop 1 -t 4 -framerate 30 -i frames/meteor/$LAST -vf "\
boxblur=10:2,eq=brightness=-0.3,\
drawtext=fontfile=$FONT:text='MAGIA FRACTA':fontsize=84:fontcolor=white:x=(w-tw)/2:y=h/2-150:alpha='min(1,t/0.6)':borderw=2:bordercolor=0xf2c46d@0.5,\
drawtext=fontfile=$FONT:text='魔法・武器・道具 150種':fontsize=34:fontcolor=white:x=(w-tw)/2:y=h/2-30:alpha='max(0,min(1,(t-0.4)/0.6))',\
drawtext=fontfile=$FONT:text='PvE ・ オンライン対戦 ・ 物理サンドボックス':fontsize=34:fontcolor=white:x=(w-tw)/2:y=h/2+20:alpha='max(0,min(1,(t-0.7)/0.6))',\
drawtext=fontfile=$FONT:text='建物も人も、細かく切れて崩れる':fontsize=34:fontcolor=0xf2c46d:x=(w-tw)/2:y=h/2+70:alpha='max(0,min(1,(t-1.0)/0.6))',\
fade=t=out:st=3.4:d=0.6,format=yuv420p" -c:v libx264 -preset slow -crf 18 seg/end.mp4
# crossfade chain
ORDER="title village rival fireball rift meteor end"
inputs=(); for s in $ORDER; do inputs+=(-i seg/$s.mp4); done
dur() { ffprobe -v error -show_entries format=duration -of csv=p=0 seg/$1.mp4; }
fc=""; prev="[0:v]"; off=0; i=0
for s in $ORDER; do
  if [ $i -gt 0 ]; then
    off=$(python3 -c "print(round($off + $pd - $X, 3))")
    fc+="${prev}[$i:v]xfade=transition=fade:duration=$X:offset=$off[x$i];"; prev="[x$i]"
  fi
  pd=$(dur $s); i=$((i+1))
done
ffmpeg -loglevel error -y "${inputs[@]}" -filter_complex "${fc%;}" -map "$prev" -c:v libx264 -preset slow -crf 19 -pix_fmt yuv420p -movflags +faststart -r 30 preview.mp4
ffprobe -v error -show_entries format=duration,size -of default=nw=1 preview.mp4
