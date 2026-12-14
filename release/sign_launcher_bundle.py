"""Sign every file in a launcher image with the offline release key, optionally packaging it."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile
from sign_update_manifest import sign_message


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--directory', type=Path, required=True)
    parser.add_argument('--key', type=Path, required=True)
    parser.add_argument('--version', required=True)
    parser.add_argument('--openssl', default='openssl')
    parser.add_argument('--archive', type=Path)
    args = parser.parse_args()
    root = args.directory.resolve()
    if (not re.fullmatch(r'\d{6}-main \(beta\)', args.version)
            or args.key.resolve().is_relative_to(root)
            or args.archive and args.archive.resolve().is_relative_to(root)):
        parser.error('Use a daily version and keep signing keys and archives outside the image')
    files = []
    for path in sorted(root.rglob('*')):
        if path.is_symlink(): parser.error('Launcher images cannot contain symbolic links')
        if not path.is_file() or path == root / 'bundle.json': continue
        name = path.relative_to(root).as_posix()
        if any(ord(c) < 32 for c in name) or ':' in name or '\\' in name:
            parser.error('Unsupported launcher path')
        digest = hashlib.sha256()
        with path.open('rb') as source:
            for block in iter(lambda: source.read(65536), b''): digest.update(block)
        files.append(dict(path=name, size=path.stat().st_size, sha256=digest.hexdigest()))
    if not files or len(files) > 4096: parser.error('Invalid launcher file count')
    files.sort(key=lambda entry: entry['path'])
    canonical = 'myah-launcher-bundle-v1\nML-DSA-65\n' + args.version + '\n'
    for entry in files:
        canonical += entry['path'] + '\n' + str(entry['size']) + '\n' + entry['sha256'] + '\n'
    bundle = dict(version=args.version, signatureAlgorithm='ML-DSA-65', files=files,
                  signature=sign_message(args.key, canonical.encode('utf-8'), args.openssl))
    (root / 'bundle.json').write_text(json.dumps(bundle, indent=2) + '\n', encoding='utf-8')
    if args.archive:
        if root.name != 'Myah Launcher': parser.error('The archive root must be Myah Launcher')
        with zipfile.ZipFile(args.archive, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
            for path in sorted(root.rglob('*')):
                if path.is_file(): archive.write(path, path.relative_to(root.parent).as_posix())
    print('Signed ' + str(len(files)) + ' launcher files')


if __name__ == '__main__': main()
