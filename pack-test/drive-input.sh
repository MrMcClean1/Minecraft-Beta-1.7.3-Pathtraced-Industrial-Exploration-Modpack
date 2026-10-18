#!/bin/bash
# Does the key presses and clicks the pack test asks for (packtest/request.txt), with xdotool, while the game runs.
# Usage: drive-input.sh <game dir>   (DISPLAY must be the game's display; SHOTS=<dir> also saves a screenshot after each)
GAME=${1:?game dir}
REQ="$GAME/packtest/request.txt"
# Beta pauses when its window isn't focused (there's no window manager on a test display): keep focus on it
focus() { W=$(xdotool search --name '^Minecraft' | head -1); [ -n "$W" ] && xdotool windowfocus "$W" 2>/dev/null; }
while pgrep -f "knot.KnotClien[t]" >/dev/null; do
  if [ -f "$REQ" ]; then
    read -r what a b c < "$REQ"
    W=$(xdotool search --name '^Minecraft' | head -1)
    xdotool windowfocus "$W" 2>/dev/null
    case "$what" in
      key) xdotool keydown "$a"; sleep 0.3; xdotool keyup "$a" ;;
      click) xdotool mousemove --window "$W" "$b" "$c"; sleep 0.2; xdotool mousedown "$a"; sleep 0.3; xdotool mouseup "$a" ;;
      shiftclick) xdotool mousemove --window "$W" "$b" "$c"; sleep 0.2; xdotool keydown shift; sleep 0.2; xdotool mousedown "$a"; sleep 0.3; xdotool mouseup "$a"; sleep 0.2; xdotool keyup shift ;;
      keyclick) read -r what k a b c < "$REQ"; xdotool mousemove --window "$W" "$b" "$c"; sleep 0.2; xdotool keydown "$k"; sleep 0.2; xdotool mousedown "$a"; sleep 0.3; xdotool mouseup "$a"; sleep 0.2; xdotool keyup "$k" ;;
      hold) rm -f "$REQ"; xdotool mousemove --window "$W" 640 360; ( xdotool mousedown "$a"; sleep "${b:-3}"; xdotool mouseup "$a" ) & ;;
      shot) [ -n "$SHOTS" ] && import -window "$W" "$SHOTS/$a.png" ;;
    esac
    echo "$(date +%T) $what $a $b $c (window $W)"
    sleep 0.5
    [ -n "$SHOTS" ] && import -window "$W" "$SHOTS/input-$(date +%H%M%S).png"
    rm -f "$REQ"
  fi
  focus
  sleep 0.2
done
