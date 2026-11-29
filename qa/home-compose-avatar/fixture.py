#!/usr/bin/env python3
"""Single synthetic non-person PNG, no network or real user data."""
import struct,zlib,sys
from pathlib import Path
def chunk(kind,data):
    return struct.pack(">I",len(data))+kind+data+struct.pack(">I",zlib.crc32(kind+data)&0xffffffff)
p=Path(sys.argv[1])
assert not p.exists()
row=b"\0"+bytes((230,20,160))*96
p.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",96,96,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(row*96))+chunk(b"IEND",b""))
