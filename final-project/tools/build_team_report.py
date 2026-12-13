"""Build the team report with a monochrome academic layout."""
from pathlib import Path
from html import escape
import math
import re

from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER, TA_JUSTIFY, TA_LEFT, TA_RIGHT
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (
    BaseDocTemplate, Frame, PageTemplate, Paragraph, Spacer,
    PageBreak, KeepTogether, Table, TableStyle, Flowable,
)
from reportlab.platypus.tableofcontents import TableOfContents
from reportlab.graphics.shapes import Drawing, Rect, Line, Polygon, String

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'docs/team-project-report.md'
OUTPUT = ROOT / 'output/pdf/team-project-report.pdf'
LEFT, RIGHT, TOP, BOTTOM = 30*mm, 15*mm, 20*mm, 20*mm
WIDTH = A4[0] - LEFT - RIGHT
HEIGHT = A4[1] - TOP - BOTTOM
INDENT = 12.5*mm


def register_fonts():
    candidates = [
        (Path('C:/Windows/Fonts/times.ttf'), Path('C:/Windows/Fonts/timesbd.ttf')),
        (Path('/usr/share/fonts/truetype/msttcorefonts/Times_New_Roman.ttf'),
         Path('/usr/share/fonts/truetype/msttcorefonts/Times_New_Roman_Bold.ttf')),
    ]
    for regular, bold in candidates:
        if regular.exists() and bold.exists():
            pdfmetrics.registerFont(TTFont('ReportTimes', str(regular)))
            pdfmetrics.registerFont(TTFont('ReportTimesBold', str(bold)))
            pdfmetrics.registerFontFamily('ReportTimes', normal='ReportTimes', bold='ReportTimesBold')
            return
    raise RuntimeError('Times New Roman fonts are required')


def styles():
    body = ParagraphStyle('Body', fontName='ReportTimes', fontSize=14, leading=21,
                          alignment=TA_JUSTIFY, firstLineIndent=INDENT,
                          spaceBefore=0, spaceAfter=0, textColor=colors.black,
                          allowWidows=0, allowOrphans=0, splitLongWords=True)
    return {
        'body': body,
        'heading': ParagraphStyle('Heading', parent=body, fontName='ReportTimesBold',
                                  alignment=TA_LEFT, spaceAfter=21, keepWithNext=True),
        'subheading': ParagraphStyle('Subheading', parent=body, fontName='ReportTimesBold',
                                     alignment=TA_LEFT, spaceBefore=14, spaceAfter=14, keepWithNext=True),
        'structural': ParagraphStyle('Structural', parent=body, fontName='ReportTimesBold',
                                     alignment=TA_CENTER, firstLineIndent=0,
                                     spaceAfter=21, keepWithNext=True),
        'list': ParagraphStyle('List', parent=body, leftIndent=INDENT, firstLineIndent=0),
        'reference': ParagraphStyle('Reference', parent=body, alignment=TA_LEFT, spaceAfter=7),
        'cell': ParagraphStyle('Cell', parent=body, fontSize=12, leading=14.4,
                               alignment=TA_LEFT, firstLineIndent=0),
        'caption': ParagraphStyle('Caption', parent=body, fontSize=12, leading=14.4,
                                  alignment=TA_CENTER, firstLineIndent=0, spaceAfter=14),
        'table_caption': ParagraphStyle('TableCaption', parent=body, fontSize=12, leading=14.4,
                                        alignment=TA_LEFT, firstLineIndent=0,
                                        spaceBefore=14, spaceAfter=7, keepWithNext=True),
    }


class TitlePage(Flowable):
    def __init__(self):
        super().__init__()
        self.width, self.height = WIDTH, HEIGHT-1

    def draw(self):
        c = self.canv
        center = ParagraphStyle('TitleCenter', fontName='ReportTimes', fontSize=14,
                                leading=21, alignment=TA_CENTER, textColor=colors.black)
        right = ParagraphStyle('TitleRight', parent=center, alignment=TA_RIGHT)

        def block(text, y, style=center):
            p = Paragraph(text, style)
            _, h = p.wrap(WIDTH, HEIGHT)
            p.drawOn(c, 0, y-h)
            return y-h

        y = self.height-10
        y = block('МИНИСТЕРСТВО НАУКИ И ВЫСШЕГО ОБРАЗОВАНИЯ<br/>РОССИЙСКОЙ ФЕДЕРАЦИИ', y)
        y = block('Федеральное государственное автономное образовательное<br/>учреждение высшего образования', y-10)
        y = block('«Национальный исследовательский университет ИТМО»', y-10)
        block('Факультет программной инженерии и компьютерной техники', y-10)

        title = ParagraphStyle('Title', parent=center, fontName='ReportTimesBold', fontSize=16, leading=24)
        y = block('ОТЧЁТ', self.height-260, title)
        y = block('по финальному проекту<br/>по дисциплине «Реактивная Java»', y-14)
        block('Музыкальный стриминговый сервис:<br/>каталог треков и статистика прослушиваний', y-14, center)

        block('Выполнили студенты:<br/>Назарова Дарья Дмитриевна<br/>Жилина Анжелика Дмитриевна'
              '<br/><br/>Преподаватель:<br/>Гаврилов Антон Валерьевич', self.height-490, right)
        block('Санкт-Петербург<br/>2026', 55)


def figure(which):
    d = Drawing(WIDTH, 288)

    def box(x, y, w, text):
        d.add(Rect(x, y, w, 44, fillColor=colors.white,
                   strokeColor=colors.black, strokeWidth=.7))
        lines = text.split('|')
        for i, line in enumerate(lines):
            baseline = y+22+(len(lines)-1)*7-i*14-4
            d.add(String(x+w/2, baseline, line, textAnchor='middle',
                         fontName='ReportTimes', fontSize=12, fillColor=colors.black))

    def arrow(x1, y1, x2, y2):
        d.add(Line(x1, y1, x2, y2, strokeColor=colors.black, strokeWidth=.7))
        angle = math.atan2(y2-y1, x2-x1)
        points = [x2, y2]
        for offset in (-.4, .4):
            points += [x2-6*math.cos(angle+offset), y2-6*math.sin(angle+offset)]
        d.add(Polygon(points, fillColor=colors.black, strokeColor=colors.black))

    if which == 0:
        box(147, 240, 172, 'app|Главное окно')
        box(0, 164, 205, 'catalog|Каталог')
        box(WIDTH-205, 164, 205, 'statistics-adapter|Адаптер статистики')
        box(147, 86, 172, 'shared-api|Общие модели')
        box(0, 4, 205, 'GeneratedTrackSource|Генератор треков')
        box(WIDTH-205, 4, 205, 'streaming-statistics|Расчёты и Swing-панель')
        arrow(180, 240, 102, 208)
        arrow(285, 240, WIDTH-102, 208)
        arrow(140, 164, 195, 130)
        arrow(WIDTH-140, 164, 270, 130)
        arrow(55, 164, 55, 48)
        arrow(WIDTH-55, 164, WIDTH-55, 48)
    else:
        left = ['Flowable.generate|Треки по запросу', 'subscribeOn и timer|Темп поступления',
                'buffer(25), combineLatest|Снимки и фильтры', 'FxScheduler|Каталог JavaFX']
        right = ['ListeningEvent и автопоток|Кнопка и PlayEventSource',
                 'Адаптер и Flowable.merge|Общий вход статистики',
                 'Накопление, sample|Снимок статистики',
                 'SwingScheduler|Панель статистики']
        for labels, x in [(left, 0), (right, WIDTH-205)]:
            for i, text in enumerate(labels):
                y = 240-i*78
                box(x, y, 205, text)
                if i < 3:
                    arrow(x+102.5, y, x+102.5, y-34)
    return d


class ReportDocument(BaseDocTemplate):
    def __init__(self, path):
        super().__init__(str(path), pagesize=A4, leftMargin=LEFT, rightMargin=RIGHT,
                         topMargin=TOP, bottomMargin=BOTTOM,
                         title='Музыкальный стриминговый сервис. Отчёт по финальному проекту',
                         author='Назарова Д. Д.; Жилина А. Д.',
                         subject='Каталог треков и статистика прослушиваний')
        frame = Frame(LEFT, BOTTOM, WIDTH, HEIGHT, leftPadding=0, rightPadding=0,
                      topPadding=0, bottomPadding=0, id='body')
        self.addPageTemplates(PageTemplate(id='report', frames=[frame], onPage=self.page_number))

    @staticmethod
    def page_number(canvas, doc):
        if doc.page > 1:
            canvas.setFillColor(colors.black)
            canvas.setFont('ReportTimes', 12)
            canvas.drawCentredString(A4[0]/2, 12.5*mm, str(doc.page))

    def afterFlowable(self, flowable):
        if hasattr(flowable, 'toc_level'):
            text = flowable.getPlainText()
            key = flowable.bookmark_key
            self.canv.bookmarkPage(key)
            self.notify('TOCEntry', (flowable.toc_level, text, self.page, key))


def story(page_count):
    s = styles()
    out = [TitlePage(), PageBreak()]
    lines = SOURCE.read_text(encoding='utf-8-sig').splitlines()
    paragraph, first_section, heading_index, figure_index = [], True, 0, 0
    references = False

    def flush():
        if paragraph:
            out.append(Paragraph(escape(' '.join(paragraph)), s['reference' if references else 'body']))
            paragraph.clear()

    i = 0
    while i < len(lines):
        line = lines[i].strip()
        if line.startswith('# '):
            i += 1
            continue
        if line.startswith('## '):
            flush()
            if not first_section:
                out.append(PageBreak())
            first_section = False
            title = line[3:]
            references = title == 'СПИСОК ИСПОЛЬЗОВАННЫХ ИСТОЧНИКОВ'
            numbered = bool(re.match(r'\d+ ', title))
            p = Paragraph(escape(title), s['heading' if numbered else 'structural'])
            if title not in ('РЕФЕРАТ', 'СОДЕРЖАНИЕ'):
                p.toc_level, p.bookmark_key = 0, f'section-{heading_index}'
                heading_index += 1
            out.append(p)
            if title == 'РЕФЕРАТ':
                out.append(Paragraph(f'Отчёт содержит {page_count} страниц, 2 рисунка, 1 таблицу, 3 источника.', s['body']))
                out.append(Spacer(1, 21))
            elif title == 'СОДЕРЖАНИЕ':
                toc = TableOfContents()
                toc.dotsMinLevel = 0
                toc.levelStyles = [
                    ParagraphStyle('TocSection', fontName='ReportTimes', fontSize=14, leading=21,
                                   leftIndent=0, firstLineIndent=0, spaceBefore=4, textColor=colors.black),
                    ParagraphStyle('TocSubsection', fontName='ReportTimes', fontSize=14, leading=21,
                                   leftIndent=7*mm, firstLineIndent=0, textColor=colors.black),
                ]
                out.append(toc)
        elif line.startswith('### '):
            flush()
            p = Paragraph(escape(line[4:]), s['subheading'])
            p.toc_level, p.bookmark_key = 1, f'section-{heading_index}'
            heading_index += 1
            out.append(p)
        elif line.startswith('```mermaid'):
            flush()
            i += 1
            while i < len(lines) and not lines[i].startswith('```'):
                i += 1
            caption = ['Рисунок 1 - Состав приложения', 'Рисунок 2 - Обработка данных каталога и событий'][figure_index]
            out.append(KeepTogether([Spacer(1, 14), figure(figure_index), Spacer(1, 7),
                                    Paragraph(caption, s['caption'])]))
            figure_index += 1
        elif line.startswith('Таблица '):
            flush()
            out.append(Paragraph(escape(line), s['table_caption']))
        elif line.startswith('|'):
            flush()
            rows = []
            while i < len(lines) and lines[i].startswith('|'):
                cells = [v.strip() for v in lines[i].strip('|').split('|')]
                if not all(re.fullmatch(r'[-: ]+', v) for v in cells):
                    rows.append([Paragraph(escape(v), s['cell']) for v in cells])
                i += 1
            t = Table(rows, colWidths=[90, 110, WIDTH-200], repeatRows=1, hAlign='LEFT')
            t.setStyle(TableStyle([
                ('GRID', (0, 0), (-1, -1), .5, colors.black),
                ('VALIGN', (0, 0), (-1, -1), 'TOP'),
                ('LEFTPADDING', (0, 0), (-1, -1), 5), ('RIGHTPADDING', (0, 0), (-1, -1), 5),
                ('TOPPADDING', (0, 0), (-1, -1), 5), ('BOTTOMPADDING', (0, 0), (-1, -1), 5),
            ]))
            out.extend([t, Spacer(1, 14)])
            continue
        elif re.match(r'^\d+\) ', line):
            flush()
            out.append(Paragraph(escape(line), s['list']))
        elif not line:
            flush()
        else:
            paragraph.append(line)
        i += 1
    flush()
    assert figure_index == 2
    return out


def main():
    from pypdf import PdfReader
    register_fonts()
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    count = 0
    for _ in range(3):
        doc = ReportDocument(OUTPUT)
        doc.multiBuild(story(count))
        actual = len(PdfReader(OUTPUT).pages)
        if actual == count:
            print(OUTPUT)
            print(f'Pages: {actual}')
            return
        count = actual
    raise RuntimeError('Page count did not stabilize')


if __name__ == '__main__':
    main()
