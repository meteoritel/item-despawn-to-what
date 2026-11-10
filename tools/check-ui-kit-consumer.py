"""核对 itemDespawn 已切换为独立 UI Kit 消费者。"""
from pathlib import Path
from zipfile import ZipFile
import json
import sys
from toolslib.checks import CheckResult, Finding, run

def check(root: Path) -> CheckResult:
    findings = []
    old_java = root / 'common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit'
    old_dev = root / 'common/src/dev/java/com/meteorite/itemdespawntowhat/client/debug/kit'
    if old_java.exists(): findings.append(Finding(str(old_java), '旧实现退出', '宿主仍包含旧 kit 源码'))
    if old_dev.exists(): findings.append(Finding(str(old_dev), '纯样例退出', '宿主仍包含纯 kit 开发样例'))
    for source_root in (root / 'common', root / 'fabric', root / 'neoforge'):
        for path in source_root.rglob('*.java'):
            text = path.read_text(encoding='utf-8')
            if 'com.meteorite.itemdespawntowhat.client.ui.kit' in text:
                findings.append(Finding(str(path), '旧包引用', '仍引用旧 kit 包'))
            if 'com.meteorite.meteosuikit.internal' in text:
                findings.append(Finding(str(path), '内部实现引用', '消费者不得引用库 internal'))
    props = dict(line.split('=', 1) for line in (root / 'gradle.properties').read_text(encoding='utf-8').splitlines() if '=' in line and not line.startswith('#'))
    version = props['version']
    library_version = props['meteos_ui_kit_version']
    for module in ('fabric', 'neoforge'):
        path = root / module / 'build/libs' / f"itemdespawntowhat-{module}-1.21.1-{version}.jar"
        if not path.is_file():
            findings.append(Finding(str(path), '宿主归档', '缺少当前平台 jar'))
            continue
        with ZipFile(path) as jar:
            names = set(jar.namelist())
            nested = [n for n in names if n.endswith(f'-{library_version}.jar') and ('meteos-ui-kit-' in n)]
            if len(nested) != 1:
                findings.append(Finding(str(path), '库内嵌', f'应内嵌一个 {library_version} 平台库，实际 {nested}'))
            if any('com/meteorite/itemdespawntowhat/client/ui/kit/' in n for n in names):
                findings.append(Finding(str(path), '旧实现归档', '平台 jar 仍含旧 kit 类'))
            if any('com/meteorite/itemdespawntowhat/mixin/client/DisplayPreviewAccessor' in n for n in names):
                findings.append(Finding(str(path), '平台接线退出', '宿主仍含库专用 Display accessor'))
            nested_name = nested[0] if nested else None
            if nested_name:
                with ZipFile(jar.open(nested_name)) as library:
                    if any('com/meteorite/itemdespawntowhat/client/ui/kit/' in n for n in library.namelist()):
                        findings.append(Finding(str(path), '库归档', '内嵌库混入宿主旧包'))
    return CheckResult(findings, success='独立 UI Kit 消费、旧实现退出和平台内嵌检查通过。')

if __name__ == '__main__':
    sys.exit(run(check, __doc__))
