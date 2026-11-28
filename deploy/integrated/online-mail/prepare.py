#!/usr/bin/env python
# Enable the fixed-version notifier without replacing existing channel configuration.
from __future__ import print_function
import hashlib
import os
import shutil
import sys

START = '/data/run/start_game.sh'
ASSETS = os.path.dirname(os.path.abspath(__file__))
INSTALL = '/data/channel-manager/online-mail'
CANONICAL_LEVEL70_SHA256 = 'cf45f4e8514c3bf560dd322c146f8441249f6c28246ec8566dcf9ebc4e1b2eb7'
LEVEL_PATCH_OFFSETS = (
    (0x00318c3b, 0), (0x00318c79, 0), (0x00318cc4, 0), (0x0061af55, 0),
    (0x0061b0f3, 0), (0x0061b8f6, 0), (0x0061dd28, -1), (0x0061ee9c, -1),
    (0x006224a8, -1), (0x00622659, 0), (0x00622929, 0), (0x00622941, 0),
    (0x00641d4b, -1), (0x00647ece, 0), (0x00647eda, 0),
)
MARKER = '# DNF_ONLINE_MAIL_NOTIFY'
ANCHOR = 'LD_PRELOAD=/dp2/libhook.so ./df_game_r $channel_name start'

REPLACEMENT = '''# DNF_ONLINE_MAIL_NOTIFY
dnf_mail_lib=/data/channel-manager/online-mail/mail_notify.so
dnf_mail_hashes=/data/channel-manager/online-mail/supported-sha256.txt
dnf_mail_hash=$(sha256sum ./df_game_r 2>/dev/null | awk '{print $1}')
if [ -r "$dnf_mail_lib" ] && [ -r "$dnf_mail_hashes" ] && [ -n "$dnf_mail_hash" ] && grep -Fxq "$dnf_mail_hash" "$dnf_mail_hashes"; then
  DNF_MAIL_NOTIFY_SUPPORTED=1 DNF_MAIL_NOTIFY_DIR=/data/channel-manager/mail-notify LD_PRELOAD="$dnf_mail_lib:/dp2/libhook.so" ./df_game_r "$channel_name" start
else
  LD_PRELOAD=/dp2/libhook.so ./df_game_r "$channel_name" start
fi'''


def install_assets(source=ASSETS, destination=INSTALL):
    if not os.path.isdir(destination):
        os.makedirs(destination)
    for name in ('mail_notify.so', 'supported-sha256.txt'):
        src = os.path.join(source, name)
        dst = os.path.join(destination, name)
        if os.path.exists(dst):
            with open(src, 'rb') as left, open(dst, 'rb') as right:
                if left.read() == right.read():
                    continue
            backup = dst + '.before-update'
            if not os.path.exists(backup):
                shutil.copy2(dst, backup)
        temporary = dst + '.tmp'
        shutil.copy2(src, temporary)
        os.rename(temporary, dst)
    register_runtime_game_hash(destination)


def register_runtime_game_hash(destination=INSTALL):
    hash_file = os.path.join(destination, 'supported-sha256.txt')
    if not os.path.isfile(hash_file):
        return
    with open(hash_file, 'r') as stream:
        existing = [line.strip() for line in stream if line.strip()]
    known = set(existing)
    added = False
    for binary in ('/data/df_game_r', '/home/neople/game/df_game_r'):
        if not os.path.isfile(binary):
            continue
        actual_hash, norm_hash = compute_hashes(binary)
        if norm_hash == CANONICAL_LEVEL70_SHA256 and actual_hash not in known:
            existing.append(actual_hash)
            known.add(actual_hash)
            added = True
    if added:
        tmp = hash_file + '.tmp'
        with open(tmp, 'w') as stream:
            stream.write('\n'.join(existing) + '\n')
        os.rename(tmp, hash_file)


def compute_hashes(binary_path):
    actual = hashlib.sha256()
    normalized = hashlib.sha256()
    points = sorted(LEVEL_PATCH_OFFSETS, key=lambda item: item[0])
    idx = 0
    offset = 0
    with open(binary_path, 'rb') as stream:
        while True:
            chunk = stream.read(65536)
            if not chunk:
                break
            actual.update(chunk)
            chunk_end = offset + len(chunk)
            if idx < len(points) and points[idx][0] < chunk_end:
                buf = bytearray(chunk)
                while idx < len(points) and points[idx][0] < chunk_end:
                    off, delta = points[idx]
                    if off >= offset:
                        buf[off - offset] = 70 + delta
                    idx += 1
                normalized.update(bytes(buf))
            else:
                normalized.update(chunk)
            offset = chunk_end
    return actual.hexdigest(), normalized.hexdigest()


def prepare(path=START):
    if not os.path.isfile(path):
        print('Online mail: game startup script not found; notifications remain unavailable')
        return False
    with open(path) as stream:
        original = stream.read()
    if MARKER in original:
        return True
    if original.count(ANCHOR) != 1:
        print('Online mail: unsupported custom startup script; notifications remain unavailable')
        return False
    backup = path + '.before-online-mail'
    if not os.path.exists(backup):
        with open(backup, 'w') as stream:
            stream.write(original)
        os.chmod(backup, os.stat(path).st_mode & 0o777)
    temporary = path + '.online-mail.tmp'
    with open(temporary, 'w') as stream:
        stream.write(original.replace(ANCHOR, REPLACEMENT))
    os.chmod(temporary, os.stat(path).st_mode & 0o777)
    os.rename(temporary, path)
    print('Online mail: channel startup prepared')
    return True


if __name__ == '__main__':
    install_assets()
    prepare(sys.argv[1] if len(sys.argv) > 1 else START)
