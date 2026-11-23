"""Extract actual body page numbers from a rendered PDF; never guess pagination."""
import argparse, json, re
from pathlib import Path
import pdfplumber
parser=argparse.ArgumentParser();parser.add_argument('pdf',type=Path);args=parser.parse_args()
root=Path(__file__).resolve().parent
normalize=lambda text:re.sub(r'\s+','',text)
headings=[m.group(1) for m in re.finditer(r'^#{1,2} (.+)$',(root/'thesis.md').read_text(),re.M) if m.group(1) not in ('摘要','Abstract')]
with pdfplumber.open(args.pdf) as pdf:
    texts=[p.extract_text() or '' for p in pdf.pages]
start=next(i for i,text in enumerate(texts) if '软件工程学习经常从已有项目开始' in normalize(text))
found={}
for i,text in enumerate(texts[start:]):
    lines={normalize(line) for line in text.splitlines()}
    for heading in headings:
        if normalize(heading) in lines:found.setdefault(heading,i+1)
missing=set(headings)-found.keys()
if missing:raise RuntimeError(f'Headings not found on rendered pages: {missing}')
(root/'toc-pages.json').write_text(json.dumps(found,ensure_ascii=False,indent=2)+'\n')
print(f'{len(texts)} physical pages, body starts at {start+1}, {len(found)} headings mapped')
