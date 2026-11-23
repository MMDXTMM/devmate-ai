"""Build the editable thesis from Markdown and audited public experiment metadata.
Use the Python interpreter returned by Codex workspace dependencies.
"""
from pathlib import Path
import re, json, argparse
from PIL import Image, ImageDraw, ImageFont
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_LINE_SPACING, WD_TAB_ALIGNMENT, WD_TAB_LEADER
from docx.enum.section import WD_SECTION_START
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.font_manager import FontProperties

ROOT = Path(__file__).resolve().parent
FIG = ROOT / 'figures'
FIG.mkdir(exist_ok=True)
FONT = '/System/Library/Fonts/STHeiti Light.ttc'
HEADING_FONT = '/System/Library/Fonts/STHeiti Medium.ttc'
INK = '#18262f'; LINE = '#52616b'; FILL = '#f5f7f8'

def ft(size=40, bold=False):
    return ImageFont.truetype(HEADING_FONT if bold else FONT, size)

def canvas(w,h):
    im=Image.new('RGB',(w,h),'white')
    return im,ImageDraw.Draw(im)

def box(draw, xy, lines, size=38):
    draw.rounded_rectangle(xy,radius=12,fill=FILL,outline=LINE,width=3)
    x0,y0,x1,y1=xy
    lineheight=size*1.45
    y=(y0+y1-len(lines)*lineheight)/2
    for line in lines:
        draw.text(((x0+x1)/2,y),line,font=ft(size),anchor='mt',fill=INK)
        y+=lineheight

def arrow(draw,start,end):
    draw.line([start,end],fill=LINE,width=4)
    import math
    angle=math.atan2(end[1]-start[1],end[0]-start[0]); length=18
    points=[end,(end[0]-length*math.cos(angle-.45),end[1]-length*math.sin(angle-.45)),(end[0]-length*math.cos(angle+.45),end[1]-length*math.sin(angle+.45))]
    draw.polygon(points,fill=LINE)

def diagrams():
    im,d=canvas(1600,490)
    labels=[['导入仓库','固定源码版本'],['先看用途','模块与流程'],['选择一个问题','定位真实证据'],['阅读实现','继续深入追问']]
    for i,label in enumerate(labels):
        x=30+i*400;box(d,(x,100,x+340,330),label,40)
        if i<3:arrow(d,(x+340,215),(x+395,215))
    d.text((800,410),'每一步保留项目、版本和失败反馈',font=ft(36),anchor='mm',fill=INK)
    im.save(FIG/'use-flow.png')
    im,d=canvas(1600,960)
    rows=[(40,['Vue 3 工作台','用途 · 模块 · 流程 · 源码 · 问答 · 评测']),
          (255,['Spring Boot 业务层','账号权限 · 项目版本 · 任务状态 · 接口校验']),
          (470,['知识索引与受控工具','扫描解析 · 证据校验 · 检索预算 · 只读取证'])]
    for y,text in rows:
        box(d,(100,y,1500,y+150),text,40)
        arrow(d,(800,y+150),(800,y+205))
    for x,text in [(80,['MySQL','业务记录与审计']),(600,['受限工作区','Git与源码索引']),(1120,['模型适配器','超时与显式调用'])]:
        box(d,(x,730,x+400,900),text,36)
    im.save(FIG/'architecture.png')
    im,d=canvas(1600,980)
    box(d,(600,40,1000,210),['project','项目与revision'],36)
    for x,text in [(50,['knowledge_document','文件与版本']),(600,['conversation','会话与模型']),(1150,['evaluation_case','固定题目与预期'])]:
        box(d,(x,350,x+400,520),text,32)
        d.line([(800,210),(800,275),(x+200,275)],fill=LINE,width=3)
        arrow(d,(x+200,275),(x+200,350))
    for x,text in [(50,['knowledge_chunk','片段与行号']),(600,['conversation_message','消息与证据']),(1150,['evaluation_run','历史指标与audit'])]:
        box(d,(x,700,x+400,870),text,32)
        if x<1100:arrow(d,(x+200,520),(x+200,700))
    d.line([(1000,125),(1580,125),(1580,785)],fill=LINE,width=3)
    arrow(d,(1580,785),(1550,785))
    d.text((800,945),'箭头表示主线一对多归属关系；运行另保存当时的题目快照',font=ft(31),anchor='mm',fill=INK)
    im.save(FIG/'data-model.png')
    im,d=canvas(1600,1080)
    xs=[190,650,1240]
    for x,label in zip(xs,['请求与业务服务','状态服务','Git与解析适配器']):
        d.text((x,45),label,font=ft(35),anchor='mm',fill=INK)
        d.line([(x,95),(x,1010)],fill='#bac3c8',width=3)
    steps=[(180,0,1,'准备短事务：权限、占位、任务'),(330,1,0,'返回准备结果并结束事务'),
           (480,0,2,'获取固定revision并扫描解析'),(630,2,0,'返回索引计划或失败'),
           (780,0,1,'完成短事务：保存索引与终态'),(930,1,0,'返回任务结果')]
    for y,a,b,label in steps:
        arrow(d,(xs[a],y),(xs[b],y))
        mid=(xs[a]+xs[b])/2
        w=d.textlength(label,font=ft(29))
        d.rectangle((mid-w/2-12,y-58,mid+w/2+12,y-12),fill='white')
        d.text((mid,y-44),label,font=ft(29),anchor='mm',fill=INK)
    im.save(FIG/'import-sequence.png')
    data=json.loads((ROOT.parent/'benchmarks/retrieval/results/itsdangerous-20261123.json').read_text())
    runs=[next(x['run'] for x in data['runs'] if x['budget']==b) for b in (800,4000)]
    keys=['recallAtK','precisionAtK','hitRateAtK','meanReciprocalRank']
    labels=['Recall@3','Precision@3','HitRate@3','MRR']
    plt.rcParams.update({'font.size':11,'axes.spines.top':False,'axes.spines.right':False})
    fig,ax=plt.subplots(figsize=(7.2,3.9),layout='constrained')
    import numpy as np
    x=np.arange(4)
    for i,(budget,color) in enumerate([(800,'#6e8795'),(4000,'#c5d2d8')]):
        vals=[runs[i][key] for key in keys]
        bars=ax.bar(x+(i-.5)*.34,vals,.32,label=f'Budget {budget}',color=color,edgecolor='#40515c',linewidth=.6)
        ax.bar_label(bars,fmt='%.3f',padding=4,fontsize=9)
    ax.set_xticks(x,labels);ax.set_ylim(0,1);ax.set_ylabel('Score');ax.legend(frameon=False,loc='upper right')
    ax.grid(axis='y',color='#e2e5e7',linewidth=.7);ax.set_axisbelow(True)
    fig.savefig(FIG/'retrieval-metrics.png',dpi=220);plt.close(fig)


def set_font(style,cn,size,bold=False):
    style.font.name='Times New Roman';style.font.size=Pt(size);style.font.bold=bold;style.font.color.rgb=RGBColor(0,0,0)
    rpr=style.element.get_or_add_rPr(); fonts=rpr.rFonts
    if fonts is None:fonts=OxmlElement('w:rFonts');rpr.insert(0,fonts)
    for k,v in [('ascii','Times New Roman'),('hAnsi','Times New Roman'),('eastAsia',cn)]:fonts.set(qn('w:'+k),v)

def field(par,code,cached='1'):
    r=par.add_run()
    begin=OxmlElement('w:fldChar');begin.set(qn('w:fldCharType'),'begin');r._r.append(begin)
    instr=OxmlElement('w:instrText');instr.set(qn('xml:space'),'preserve');instr.text=' '+code+' ';r._r.append(instr)
    sep=OxmlElement('w:fldChar');sep.set(qn('w:fldCharType'),'separate');r._r.append(sep)
    t=OxmlElement('w:t');t.text=cached;r._r.append(t)
    end=OxmlElement('w:fldChar');end.set(qn('w:fldCharType'),'end');r._r.append(end)

def page_setup(s):
    s.page_width=Cm(21);s.page_height=Cm(29.7)
    s.top_margin=Cm(3.5);s.bottom_margin=Cm(2.5);s.left_margin=Cm(2.5);s.right_margin=Cm(2.5)
    s.header_distance=Cm(1.5);s.footer_distance=Cm(1.3)

def add_footer(s,start=1,fmt='decimal'):
    s.footer.is_linked_to_previous=False
    p=s.footer.paragraphs[0];p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.first_line_indent=Cm(0);field(p,'PAGE')
    for r in p.runs:r.font.size=Pt(10.5)
    # New sections inherit numbering properties; keep one format per section.
    for inherited in list(s._sectPr.findall(qn('w:pgNumType'))):
        s._sectPr.remove(inherited)
    n=OxmlElement('w:pgNumType');n.set(qn('w:start'),str(start));n.set(qn('w:fmt'),fmt);s._sectPr.append(n)

def no_split(row):
    prop=row._tr.get_or_add_trPr();el=OxmlElement('w:cantSplit');prop.append(el)

def add_table(doc,rows):
    table=doc.add_table(rows=1,cols=len(rows[0]));table.alignment=WD_TABLE_ALIGNMENT.CENTER
    table.autofit=False
    cols=len(rows[0]);lens=[max(len(r[i]) for r in rows) for i in range(cols)]
    weights=[min(max(n,8),28) for n in lens];total=sum(weights)
    for col,weight in zip(table.columns,weights):col.width=Cm(16*weight/total)
    for i,cells in enumerate(rows):
        row=table.rows[0] if i==0 else table.add_row()
        no_split(row)
        if i==0:
            repeat=OxmlElement('w:tblHeader');row._tr.get_or_add_trPr().append(repeat)
        for j,text in enumerate(cells):
            cell=row.cells[j];cell.width=Cm(16*weights[j]/total);cell.vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.CENTER
            props=cell._tc.get_or_add_tcPr()
            borders=OxmlElement('w:tcBorders')
            for edge in ('top','left','bottom','right'):
                b=OxmlElement('w:'+edge);b.set(qn('w:val'),'single');b.set(qn('w:sz'),'4');b.set(qn('w:color'),'D9D9D9');borders.append(b)
            props.append(borders)
            margins=OxmlElement('w:tcMar')
            for edge in ('top','left','bottom','right'):
                e=OxmlElement('w:'+edge);e.set(qn('w:w'),'95');e.set(qn('w:type'),'dxa');margins.append(e)
            props.append(margins)
            if i==0:
                sh=OxmlElement('w:shd');sh.set(qn('w:fill'),'EEF1F3');props.append(sh)
            p=cell.paragraphs[0];p.style='Table Body';p.add_run(text)
            if i==0:
                for run in p.runs:run.bold=True
    doc.add_paragraph().paragraph_format.space_after=Pt(0)

def build(page_map=None):
    doc=Document();s=doc.sections[0];page_setup(s)
    styles=doc.styles
    set_font(styles['Normal'],'Songti SC',12)
    pf=styles['Normal'].paragraph_format;pf.line_spacing_rule=WD_LINE_SPACING.EXACTLY;pf.line_spacing=Pt(22)
    pf.space_after=Pt(0);pf.first_line_indent=Cm(.85);pf.widow_control=True
    set_font(styles['Title'],'Heiti SC',18,True)
    styles['Title'].paragraph_format.first_line_indent=Cm(0)
    styles['Title'].paragraph_format.space_before=Pt(0)
    for style in styles:
        if style.type==1:
            ppr=style.element.find(qn('w:pPr'))
            if ppr is not None:
                for border in list(ppr.findall(qn('w:pBdr'))):ppr.remove(border)

    for name,sz in [('Heading 1',16),('Heading 2',14),('Heading 3',12)]:
        set_font(styles[name],'Heiti SC',sz,True)
        pf=styles[name].paragraph_format;pf.first_line_indent=Cm(0);pf.keep_with_next=True
        pf.space_before=Pt(20 if name=='Heading 1' else 15);pf.space_after=Pt(14 if name=='Heading 1' else 10)
        pf.line_spacing=1.25
        if name=='Heading 1':pf.alignment=WD_ALIGN_PARAGRAPH.CENTER
    for name in ('Table Body','TOC Entry','Figure Caption'):
        if name not in styles:styles.add_style(name,1)
        set_font(styles[name],'Songti SC',10.5 if name!='TOC Entry' else 12)
        pf=styles[name].paragraph_format;pf.first_line_indent=Cm(0);pf.line_spacing=1.25;pf.space_after=Pt(6)
    styles['Figure Caption'].paragraph_format.alignment=WD_ALIGN_PARAGRAPH.CENTER
    styles['Figure Caption'].paragraph_format.keep_with_next=False
    # Cover intentionally omits the reference university's identity and unsigned declarations.
    p=doc.add_paragraph();p.paragraph_format.space_after=Pt(50)
    p=doc.add_paragraph('本科毕业设计论文',style='Title');p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_after=Pt(44)
    p=doc.add_paragraph('面向初学者的代码仓库理解与\n证据问答系统的设计与实现',style='Title');p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.line_spacing=1.7;p.paragraph_format.space_after=Pt(24)
    p=doc.add_paragraph('Design and Implementation of a Repository Understanding\nand Evidence Grounded Question Answering System for Beginners')
    p.alignment=WD_ALIGN_PARAGRAPH.CENTER;p.paragraph_format.first_line_indent=Cm(0);p.paragraph_format.space_after=Pt(36)
    for text in ['学校名称：待填写','学院班级：待填写','专业名称：软件工程','学生姓名：待填写','学号：待填写','指导教师：待填写','2026年11月']:
        p=doc.add_paragraph(text);p.alignment=WD_ALIGN_PARAGRAPH.CENTER;p.paragraph_format.first_line_indent=Cm(0);p.paragraph_format.space_after=Pt(8)
    front=doc.add_section(WD_SECTION_START.NEW_PAGE);page_setup(front);add_footer(front,1,'upperRoman')
    lines=(ROOT/'thesis.md').read_text().splitlines()
    headings=[(len(m[1]),m[2]) for line in lines if (m:=re.match(r'^(#{1,2}) (.+)$',line))]
    index=0;seen_front=False;body_started=False
    while index<len(lines):
        line=lines[index].strip()
        if not line:index+=1;continue
        if line.startswith('# '):
            title=line[2:]
            if title=='1 绪论':
                doc.add_page_break()
                p=doc.add_paragraph('目 录',style='Heading 1')
                for level,text in headings:
                    if text in ('摘要','Abstract'):continue
                    p=doc.add_paragraph(style='TOC Entry');p.paragraph_format.left_indent=Cm(.7 if level==2 else 0)
                    p.paragraph_format.tab_stops.add_tab_stop(Cm(15.4),WD_TAB_ALIGNMENT.RIGHT,WD_TAB_LEADER.DOTS)
                    p.add_run(text+'\t'+str((page_map or {}).get(text,'')))
                body=doc.add_section(WD_SECTION_START.NEW_PAGE);page_setup(body);add_footer(body,1)
                body_started=True
            elif seen_front or body_started:doc.add_page_break()
            doc.add_paragraph(title,style='Heading 1');seen_front=True;index+=1;continue
        if line.startswith('## '):doc.add_paragraph(line[3:],style='Heading 2');index+=1;continue
        if line.startswith('!['):
            m=re.match(r'!\[(.+)\]\((.+)\)',line)
            p=doc.add_paragraph();p.paragraph_format.first_line_indent=Cm(0);p.paragraph_format.keep_with_next=True
            p.paragraph_format.space_before=Pt(8);p.paragraph_format.line_spacing=1
            p.alignment=WD_ALIGN_PARAGRAPH.CENTER
            pic=p.add_run().add_picture(str(ROOT/m[2]),width=Cm(15.4))
            pic._inline.docPr.set('descr',m[1])
            doc.add_paragraph(m[1],style='Figure Caption');index+=1;continue
        if line.startswith('|'):
            rows=[]
            while index<len(lines) and lines[index].strip().startswith('|'):
                cells=[v.strip() for v in lines[index].strip().strip('|').split('|')]
                if not all(re.fullmatch(r'[- :]+',c) for c in cells):rows.append(cells)
                index+=1
            add_table(doc,rows);continue
        p=doc.add_paragraph(line)
        if re.match(r'^表[0-9]+\.[0-9]+ ',line):
            p.style='Figure Caption';p.paragraph_format.keep_with_next=True
        if re.match(r'^\[\d+\]',line):
            p.paragraph_format.first_line_indent=Cm(-.7);p.paragraph_format.left_indent=Cm(.7)
            for r in p.runs:r.font.size=Pt(10.5)
        if line.startswith('关键词：') or line.startswith('Keywords:'):
            p.paragraph_format.first_line_indent=Cm(0);p.paragraph_format.space_before=Pt(10)
        if line=='Abstract' or re.match(r'^[A-Za-z]',line):p.paragraph_format.alignment=WD_ALIGN_PARAGRAPH.JUSTIFY
        index+=1
    # Update page fields in Word; body TOC is materialized by the optional page map.
    u=OxmlElement('w:updateFields');u.set(qn('w:val'),'true');doc.settings.element.append(u)
    doc.core_properties.title='面向初学者的代码仓库理解与证据问答系统的设计与实现'
    doc.core_properties.subject='软件工程毕业设计'
    doc.core_properties.author=''
    doc.core_properties.comments=''
    out=ROOT/'DevMate_AI_毕业论文初稿.docx';doc.save(out);print(out)
    print('Chinese characters:',len(re.findall(r'[\u4e00-\u9fff]',(ROOT/'thesis.md').read_text())))

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--page-map',type=Path);args=parser.parse_args()
    diagrams();build(json.loads(args.page_map.read_text()) if args.page_map else None)
