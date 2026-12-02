"""Build from source with the installed Android SDK when Gradle cannot run offline."""
import os
from pathlib import Path
import re
import subprocess
import zipfile
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SDK = Path(os.environ.get('ANDROID_HOME', Path.home() / 'Android/Sdk'))
JAVA = Path(os.environ.get('JAVA_HOME', '/opt/android-studio/jbr')) / 'bin'
BUILD_TOOLS = SDK / 'build-tools/36.1.0'
BUILD = ROOT / 'app/build/offline'
ANDROID = SDK / 'platforms/android-35/android.jar'
NS = 'http://schemas.android.com/apk/res/android'

def run(*args):
    subprocess.run([str(arg) for arg in args], check=True)

for name in ('classes', 'dex', 'generated'):
    (BUILD / name).mkdir(parents=True, exist_ok=True)
# Clean generated inputs so removed classes cannot remain in the new package.
for folder, pattern in [('classes', '*.class'), ('dex', '*.dex'), ('generated', '*.java')]:
    for path in (BUILD/folder).rglob(pattern):
        path.unlink()
gradle = (ROOT / 'app/build.gradle').read_text()
version_code = re.search(r'versionCode\s+(\d+)', gradle).group(1)
version_name = re.search(r'versionName\s+"([^"]+)"', gradle).group(1)
ET.register_namespace('android', NS)
manifest = ET.parse(ROOT / 'app/src/main/AndroidManifest.xml')
manifest.getroot().set('package', 'com.mstw.misterwind')
manifest.getroot().set(f'{{{NS}}}versionCode', version_code)
manifest.getroot().set(f'{{{NS}}}versionName', version_name)
uses_sdk = ET.Element('uses-sdk', {f'{{{NS}}}minSdkVersion': '26', f'{{{NS}}}targetSdkVersion': '35'})
manifest.getroot().insert(0, uses_sdk)
manifest.write(BUILD/'AndroidManifest.xml', encoding='utf-8', xml_declaration=True)
run(BUILD_TOOLS/'aapt2', 'compile', '--dir', ROOT/'app/src/main/res', '-o', BUILD/'resources.zip')
run(BUILD_TOOLS/'aapt2', 'link', '-I', ANDROID, '--manifest', BUILD/'AndroidManifest.xml',
    '--java', BUILD/'generated', '-o', BUILD/'resources.apk', BUILD/'resources.zip')
sources = list((ROOT/'app/src/main/java').rglob('*.java')) + list((BUILD/'generated').rglob('*.java'))
run(JAVA/'javac', '-source', '11', '-target', '11', '-cp', ANDROID, '-d', BUILD/'classes', *sources)
with zipfile.ZipFile(BUILD/'classes.jar', 'w') as jar:
    for path in (BUILD/'classes').rglob('*.class'):
        jar.write(path, path.relative_to(BUILD/'classes'))
run(JAVA/'java', '-cp', BUILD_TOOLS/'lib/d8.jar', 'com.android.tools.r8.D8', '--lib', ANDROID,
    '--min-api', '26', '--output', BUILD/'dex', BUILD/'classes.jar')
with zipfile.ZipFile(BUILD/'resources.apk') as resources, zipfile.ZipFile(BUILD/'unsigned.apk', 'w') as apk:
    for item in resources.infolist():
        apk.writestr(item, resources.read(item.filename))
    for path in (BUILD/'dex').glob('*.dex'):
        apk.write(path, path.name)
run(BUILD_TOOLS/'zipalign', '-f', '-p', '4', BUILD/'unsigned.apk', BUILD/'aligned.apk')
output = ROOT/f'app/build/outputs/apk/debug/app-{version_name}.apk'
output.parent.mkdir(parents=True, exist_ok=True)
run(JAVA/'java', '-jar', BUILD_TOOLS/'lib/apksigner.jar', 'sign', '--ks', Path.home()/'.android/debug.keystore',
    '--ks-pass', 'pass:android', '--out', output, BUILD/'aligned.apk')
run(JAVA/'java', '-jar', BUILD_TOOLS/'lib/apksigner.jar', 'verify', output)
print(f'Built and verified {output}')
