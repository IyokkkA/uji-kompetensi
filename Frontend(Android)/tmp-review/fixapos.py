import io

p = 'app/src/main/res/values-en/strings.xml'
s = io.open(p, encoding='utf-8').read()
BS = chr(92)  # backslash
out = []
prev = ''
for ch in s:
    if ch == "'" and prev != BS:
        out.append(BS)
    out.append(ch)
    prev = ch
io.open(p, 'w', encoding='utf-8').write(''.join(out))
print('escaped ok')
