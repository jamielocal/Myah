"""Sign a Myah update manifest with an existing ML-DSA-65 key (OpenSSL 3.5+)."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tempfile
from urllib.parse import urlsplit


def sign_message(key, message_bytes, openssl):
    key_info = subprocess.run([openssl, 'pkey', '-in', str(key), '-text_pub', '-noout'],
                              check=True, capture_output=True, text=True).stdout
    if 'ML-DSA-65' not in key_info:
        raise ValueError('The signing key must be ML-DSA-65')
    with tempfile.TemporaryDirectory(prefix='myah-sign-') as directory:
        message = Path(directory) / 'message'
        signature = Path(directory) / 'signature'
        message.write_bytes(message_bytes)
        subprocess.run([openssl, 'pkeyutl', '-sign', '-rawin', '-inkey', str(key),
                        '-in', str(message), '-out', str(signature)], check=True)
        return base64.b64encode(signature.read_bytes()).decode('ascii')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--key', type=Path, required=True)
    parser.add_argument('--artifact', type=Path, required=True)
    parser.add_argument('--version', required=True)
    parser.add_argument('--url', required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--openssl', default='openssl')
    args = parser.parse_args()
    url = urlsplit(args.url)
    if (not re.fullmatch(r'\d{6}-main \(beta\)', args.version)
            or url.scheme != 'https' or not url.hostname
            or any(ord(c) < 32 or ord(c) == 127 for c in args.url)):
        parser.error('A daily release version and an HTTPS URL without control characters are required')
    if args.output.resolve() in (args.key.resolve(), args.artifact.resolve()):
        parser.error('Output must differ from the key and artifact')
    digest = hashlib.sha256()
    size = 0
    with args.artifact.open('rb') as source:
        for block in iter(lambda: source.read(65536), b''):
            size += len(block)
            digest.update(block)
    if not 0 < size <= 104857600:
        parser.error('Artifact must be between 1 byte and 100 MiB')
    manifest = dict(signatureAlgorithm='ML-DSA-65', version=args.version, url=args.url,
                    sha256=digest.hexdigest(), size=size)
    canonical = ('myah-update-manifest-v2\nML-DSA-65\n' + args.version + '\n' + args.url + '\n'
                 + manifest['sha256'] + '\n' + str(size) + '\n').encode('utf-8')
    manifest['signature'] = sign_message(args.key, canonical, args.openssl)
    args.output.write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
    print('Signed manifest written to ' + str(args.output))


if __name__ == '__main__':
    main()
