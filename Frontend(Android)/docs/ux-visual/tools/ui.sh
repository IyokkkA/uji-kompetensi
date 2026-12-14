#!/bin/bash
# Android UI helper for the ux-visual audit on the running emulator.
# usage: ui.sh dump | shot <file> | tap <text> | tapId <id> | tapxy <x> <y> | focus
export PATH="$PATH:/c/Users/Angga/AppData/Local/Android/Sdk/platform-tools"
A="adb -s emulator-5554"
CMD="$1"; shift

case "$CMD" in
  dump)
    MSYS_NO_PATHCONV=1 $A shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    MSYS_NO_PATHCONV=1 $A exec-out cat /sdcard/ui.xml > docs/ux-visual/tools/_ui.xml
    python - <<'PY'
import re
s=open('docs/ux-visual/tools/_ui.xml',encoding='utf-8',errors='ignore').read()
rows=[]
for m in re.finditer(r'<node[^>]*?/?>',s):
    t=m.group(0)
    def g(k):
        mm=re.search(k+r'="([^"]*)"',t)
        return mm.group(1) if mm else ''
    txt=g('text'); rid=g('resource-id'); cls=g('class').split('.')[-1]
    b=g('bounds'); clk=g('clickable')
    if not (txt or rid or cls in('Button','EditText','ImageButton','Switch','CheckBox')):
        continue
    nums=[int(x) for x in re.findall(r'-?\d+',b)] if b else [0,0,0,0]
    print(f"{txt[:30]:32}|{rid[:38]:40}|{cls[:16]:16}|{clk[:1]}|{b} cx={int((nums[0]+nums[2])/2)} cy={int((nums[1]+nums[3])/2)} w={nums[2]-nums[0]} h={nums[3]-nums[1]}")
PY
    ;;
  shot)
    $A exec-out screencap -p > "$1" 2>/dev/null
    echo "saved $1 $(stat -c%s "$1" 2>/dev/null) bytes"
    ;;
  tap)
    MSYS_NO_PATHCONV=1 $A shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    MSYS_NO_PATHCONV=1 $A exec-out cat /sdcard/ui.xml > docs/ux-visual/tools/_ui.xml
    XY=$(python - "$1" <<'PY'
import re,sys
want=sys.argv[1]
s=open('docs/ux-visual/tools/_ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node[^>]*?/?>',s):
    t=m.group(0)
    txt=re.search(r'text="([^"]*)"',t).group(1)
    if want.lower() in txt.lower():
        b=re.search(r'bounds="([^"]*)"',t).group(1)
        n=[int(x) for x in re.findall(r'-?\d+',b)]
        print(int((n[0]+n[2])/2), int((n[1]+n[3])/2)); break
PY
)
    if [ -z "$XY" ]; then echo "NOT FOUND: $1"; exit 1; fi
    echo "tap '$1' at $XY"
    $A shell input tap $XY
    ;;
  focus)
    $A shell dumpsys window | grep mCurrentFocus | head -1
    ;;
esac
