"""Build the stage-one PDF from Markdown using ReportLab; no app code is run."""
from pathlib import Path
import html
import re

from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (
    SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle,
    KeepTogether, PageBreak,
)
from reportlab.graphics.shapes import Drawing, Rect, String, Line, Polygon

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'output' / 'pdf' / 'stage-1-report.pdf'


def fonts():
    # Prefer portable DejaVu on Linux and Arial on Windows; embed Cyrillic glyphs.
    candidates = [
        (Path('C:/Windows/Fonts/arial.ttf'), Path('C:/Windows/Fonts/arialbd.ttf')),
        (Path('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'),
         Path('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf')),
    ]
    for regular, bold in candidates:
        if regular.exists() and bold.exists():
            pdfmetrics.registerFont(TTFont('Body', str(regular)))
            pdfmetrics.registerFont(TTFont('BodyBold', str(bold)))
            pdfmetrics.registerFontFamily('Body', normal='Body', bold='BodyBold')
            return
    raise RuntimeError('Install Arial or DejaVu Sans with Cyrillic support')


def diagram(which):
    d = Drawing(475, 390 if which == 0 else 420)
    blue = colors.HexColor('#1e526e')
    ink = colors.HexColor('#123447')

    def node(x, y, w, h, label, fill='#eef5f8'):
        d.add(Rect(x, y, w, h, rx=6, ry=6, fillColor=colors.HexColor(fill),
                   strokeColor=blue, strokeWidth=.7))
        lines = label.split('|')
        for i, line in enumerate(lines):
            d.add(String(x+w/2, y+h/2+(len(lines)-1)*5-i*10-3,
                         line, fontName='Body', fontSize=8, textAnchor='middle',
                         fillColor=ink))

    def arrow(x1, y1, x2, y2, dashed=False):
        import math
        d.add(Line(x1, y1, x2, y2, strokeColor=blue, strokeWidth=.8,
                   strokeDashArray=[3, 3] if dashed else None))
        angle = math.atan2(y2-y1, x2-x1)
        points = [x2, y2]
        for offset in (-.45, .45):
            points += [x2-6*math.cos(angle+offset), y2-6*math.sin(angle+offset)]
        d.add(Polygon(points, fillColor=blue, strokeColor=blue))

    if which == 0:
        node(151, 338, 172, 44, 'Главное приложение|Общий CSS')
        node(0, 254, 145, 48, 'catalog|Каталог Дарьи')
        node(165, 254, 145, 48, 'shared-api|DTO и контракты')
        node(330, 254, 145, 48, 'Статистика Лики|Независимый модуль', '#f4f4f4')
        arrow(195, 338, 72, 302)
        arrow(237, 338, 237, 302)
        arrow(280, 338, 402, 302, True)
        arrow(145, 278, 165, 278)
        arrow(330, 278, 310, 278)
        node(0, 176, 230, 44, 'JavaFX View / ViewModel')
        arrow(72, 254, 72, 220)
        node(0, 94, 215, 48, 'CatalogViewModel|CatalogSession')
        node(260, 94, 215, 48, 'ListeningBus|События пользователя')
        arrow(65, 176, 80, 142)
        arrow(185, 176, 350, 142)
        node(0, 12, 215, 44, 'GeneratedTrackSource|Flowable.generate')
        node(260, 12, 215, 44, 'FeatureContext|Контракт событий для Лики')
        arrow(107, 94, 107, 56)
        arrow(367, 94, 367, 56)
    else:
        left = [
            ('Flowable.generate|Треки по спросу', 368),
            ('subscribeOn|concatMapSingle timer', 300),
            ('buffer(25)|Порции треков', 232),
            ('CatalogSession|Неизменяемый снимок', 164),
            ('combineLatest|Фильтрация вне UI', 96),
            ('observeOn FX scheduler|JavaFX View', 12),
        ]
        for label, y in left:
            node(0, y, 237, 44, label)
        for a, b in zip(left, left[1:]):
            arrow(118, a[1], 118, b[1]+44)
        node(278, 368, 197, 44, 'Текст поиска|Жанр / страна / сортировка')
        node(278, 268, 197, 48, 'distinctUntilChanged|switchMap timer 300 мс')
        node(278, 168, 197, 48, 'Кнопка|Учебное прослушивание')
        node(278, 80, 197, 48, 'ListeningEvent|Контракт статистики')
        arrow(376, 368, 376, 316)
        arrow(278, 290, 237, 118)
        arrow(376, 168, 376, 128)
    return d


def inline(text):
    text = html.escape(text)
    text = re.sub(r'\*\*(.+?)\*\*', r'<b>\1</b>', text)
    return re.sub(r'`([^`]+)`', r'<font color="#155475">\1</font>', text)


def team_diagram(which):
    d = Drawing(475, 330)
    ink = colors.HexColor('#174e68')

    def box(x, y, w, text):
        d.add(Rect(x, y, w, 46, rx=3, ry=3,
                   fillColor=colors.HexColor('#eef5f8'), strokeColor=ink, strokeWidth=.7))
        lines = text.split('|')
        for i, line in enumerate(lines):
            d.add(String(x+w/2, y+28-i*12, line, fontName='Body', fontSize=8,
                         textAnchor='middle', fillColor=ink))

    def arrow(x1, y1, x2, y2):
        import math
        d.add(Line(x1, y1, x2, y2, strokeColor=ink, strokeWidth=.8))
        angle = math.atan2(y2-y1, x2-x1)
        points = [x2, y2]
        for offset in (-.45, .45):
            points += [x2-6*math.cos(angle+offset), y2-6*math.sin(angle+offset)]
        d.add(Polygon(points, fillColor=ink, strokeColor=ink))

    if which == 0:
        box(147, 278, 181, 'app|Окно и жизненный цикл')
        box(0, 192, 210, 'catalog|Каталог Дарьи')
        box(265, 192, 210, 'statistics-adapter|Провайдер и SwingNode')
        box(147, 104, 181, 'shared-api|Модели и контракты')
        box(0, 8, 210, 'GeneratedTrackSource|Источник метаданных')
        box(265, 8, 210, 'streaming-statistics Лики|Сервис, расчёты, Swing-панель')
        arrow(180, 278, 105, 238)
        arrow(295, 278, 370, 238)
        arrow(135, 192, 192, 150)
        arrow(340, 192, 282, 150)
        arrow(70, 192, 70, 54)
        arrow(405, 192, 405, 54)
    else:
        left = ['Flowable.generate|Треки по спросу', 'subscribeOn и timer|Неблокирующий темп',
                'buffer(25) и combineLatest|Снимки и фильтры', 'FxScheduler|Каталог JavaFX']
        right = ['Учебное прослушивание|ListeningEvent', 'Адаптер|Преобразование модели',
                 'observeOn и накопление|sample: снимки статистики', 'SwingScheduler|Дашборд Swing']
        for labels, x in [(left, 0), (right, 265)]:
            for i, label in enumerate(labels):
                y = 278-i*90
                box(x, y, 210, label)
                if i < 3:
                    arrow(x+105, y, x+105, y-44)
    return d


def main(team=False):
    if team:
        import sys
        sys.dont_write_bytecode = True
        from build_team_report import main as build_team_report
        return build_team_report()
    fonts()
    output = ROOT / 'output/pdf/team-project-report.pdf' if team else OUT
    source = ROOT / 'docs' / ('team-project-report.md' if team else 'stage-1-report.md')
    output.parent.mkdir(parents=True, exist_ok=True)
    styles = getSampleStyleSheet()
    styles.add(ParagraphStyle('BodyRu', fontName='Body', fontSize=10,
                             leading=14.5, spaceAfter=8, allowWidows=0, allowOrphans=0,
                             textColor=colors.HexColor('#203442')))
    styles.add(ParagraphStyle('TitleRu', parent=styles['BodyRu'], fontName='BodyBold',
                             fontSize=25, leading=31, spaceAfter=20))
    styles.add(ParagraphStyle('H2Ru', parent=styles['BodyRu'], fontName='BodyBold',
                             fontSize=15, leading=20, spaceBefore=16, spaceAfter=9,
                             keepWithNext=True, textColor=colors.HexColor('#174e68')))
    styles.add(ParagraphStyle('H3Ru', parent=styles['H2Ru'], fontSize=11,
                             leading=15, spaceBefore=10))
    styles.add(ParagraphStyle('CellRu', parent=styles['BodyRu'], fontSize=8.5,
                             leading=12, spaceAfter=0))
    styles.add(ParagraphStyle('CaptionRu', parent=styles['BodyRu'], fontSize=9,
                             alignment=TA_CENTER, textColor=colors.HexColor('#4b6574')))
    if team:
        styles['BodyRu'].fontSize = 9.5
        styles['BodyRu'].leading = 13
        styles['BodyRu'].spaceAfter = 6
        styles['H2Ru'].fontSize = 14
        styles['H2Ru'].leading = 18
        styles['H2Ru'].spaceBefore = 14
        styles['H3Ru'].fontSize = 10.5
        styles['H3Ru'].leading = 14
        styles['CellRu'].fontSize = 8
        styles['CellRu'].leading = 10.5
    lines = source.read_text(encoding='utf-8').splitlines()
    story = []
    paragraph = []
    di = 0

    def flush():
        if paragraph:
            story.append(Paragraph(inline(' '.join(paragraph)), styles['BodyRu']))
            paragraph.clear()

    i = 0
    while i < len(lines):
        line = lines[i]
        if line.startswith('```mermaid'):
            flush()
            i += 1
            while i < len(lines) and not lines[i].startswith('```'):
                i += 1
            caption = ['Рисунок 1. Архитектура и границы модулей.',
                       'Рисунок 2. Движение данных от источника до интерфейса.'][di]
            story.append(KeepTogether([team_diagram(di) if team else diagram(di), Spacer(1, 7),
                                      Paragraph(caption, styles['CaptionRu']), Spacer(1, 8)]))
            di += 1
        elif line.startswith('|'):
            flush()
            rows = []
            while i < len(lines) and lines[i].startswith('|'):
                cells = [x.strip() for x in lines[i].strip().strip('|').split('|')]
                if not all(re.fullmatch(r'[:\- ]+', x) for x in cells):
                    rows.append([Paragraph(inline(x), styles['CellRu']) for x in cells])
                i += 1
            widths = [45, 217, 237] if len(rows[0]) == 3 else [180, 319]
            table = Table(rows, colWidths=widths, repeatRows=1, hAlign='LEFT')
            table.setStyle(TableStyle([
                ('BACKGROUND', (0, 0), (-1, 0), colors.HexColor('#dcebf2')),
                ('ROWBACKGROUNDS', (0, 1), (-1, -1), [colors.white, colors.HexColor('#f4f7f9')]),
                ('GRID', (0, 0), (-1, -1), .35, colors.HexColor('#bdcfd9')),
                ('VALIGN', (0, 0), (-1, -1), 'TOP'),
                ('LEFTPADDING', (0, 0), (-1, -1), 7),
                ('RIGHTPADDING', (0, 0), (-1, -1), 7),
                ('TOPPADDING', (0, 0), (-1, -1), 6 if team else 7),
                ('BOTTOMPADDING', (0, 0), (-1, -1), 6 if team else 7),
            ]))
            if team and len(rows[0]) == 2:
                story.append(KeepTogether([table, Spacer(1, 10)]))
            else:
                story.extend([table, Spacer(1, 10)])
            continue
        elif line.startswith('#'):
            flush()
            level = len(line) - len(line.lstrip('#'))
            if not team and (line.startswith('## 4.') or line == '## Источники и проверка'):
                story.append(PageBreak())
            style = styles['TitleRu' if level == 1 else 'H2Ru' if level == 2 else 'H3Ru']
            story.append(Paragraph(inline(line.lstrip('#').strip()), style))
        elif line.startswith('- '):
            flush()
            story.append(Paragraph('• ' + inline(line[2:]), styles['BodyRu']))
        elif not line.strip():
            flush()
        else:
            paragraph.append(line)
        i += 1
    flush()

    def page(canvas, doc):
        w, h = A4
        canvas.setStrokeColor(colors.HexColor('#b7cbd7'))
        canvas.line(48, h-33, w-48, h-33)
        canvas.setFillColor(colors.HexColor('#526d7d'))
        canvas.setFont('Body', 8)
        canvas.drawString(48, h-25, 'ИТМО • Реактивное программирование • Первый этап')
        footer = 'Музыкальный сервис | Каталог и статистика | 10.12.2026' if team else 'Музыкальный сервис | Реактивный каталог | 09.12.2026'
        canvas.drawString(48, 25, footer)
        canvas.drawRightString(w-48, 25, str(doc.page))

    doc = SimpleDocTemplate(str(output), pagesize=A4, rightMargin=48, leftMargin=48,
                            topMargin=49, bottomMargin=45,
                            title='Музыкальный сервис: каталог и статистика' if team else 'Музыкальный сервис: реактивный каталог треков',
                            author='Дарья и Лика' if team else 'Учебный проект ИТМО')
    doc.build(story, onFirstPage=page, onLaterPages=page)
    print(output)


if __name__ == '__main__':
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--team', action='store_true', help='Build the report for both project modules')
    main(team=parser.parse_args().team)
