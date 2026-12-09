"""Package sources, reports and a prebuilt Windows app, excluding local tools/caches."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

root = Path(__file__).resolve().parents[1]
output = root / 'output' / 'reactive-music-catalog-windows.zip'
files = [root / p for p in ('README.md', '.gitignore', '.gitattributes', 'pom.xml', 'mvnw', 'mvnw.cmd', 'run.ps1')]
for folder in ('.mvn', 'docs', 'tools', 'output/pdf', 'output/verification'):
    files.extend(p for p in (root / folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
for module in ('shared-api', 'catalog', 'app'):
    files.append(root / module / 'pom.xml')
    files.extend(p for p in (root / module / 'src').rglob('*') if p.is_file())
files.append(root / 'app/target/app-1.0.0.jar')
files.extend((root / 'app/target/lib').glob('*.jar'))
output.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(output, 'w', compression=ZIP_DEFLATED) as archive:
    for path in sorted(set(files)):
        if not path.is_file():
            raise FileNotFoundError(path)
        archive.write(path, 'reactive-music/' + path.relative_to(root).as_posix())
with ZipFile(output) as archive:
    assert archive.testzip() is None
    assert not any('/.tools/' in n or '/.reference/' in n for n in archive.namelist())
print(f'{output} ({output.stat().st_size:,} bytes)')
