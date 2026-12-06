import json
for n,v in (("admin","ADMIN_HTML"),("display","DISPLAY_HTML")):
    open(f"src/{n}.js","w").write(f"export const {v} = {json.dumps(open(f'html/{n}.html').read())};\n")
