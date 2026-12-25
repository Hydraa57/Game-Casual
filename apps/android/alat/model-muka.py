#!/usr/bin/env python3
"""Mengubah model wajah MediaPipe (.tflite, Apache-2.0) ke bentuk ringkas yang dibaca `Jaringan.kt`.

Modelnya diambil dari paket `mediapipe` di PyPI (0.10.21), folder `mediapipe/modules`:
face_detection_short_range, face_landmark, dan selfie_segmentation. Bobotnya tidak
diubah, hanya urutannya: dari [keluar, y, x, masuk] jadi [y, x, masuk, keluar], supaya
hitungannya berjalan lurus di memori.

    pip install tflite numpy
    python3 alat/model-muka.py <map berisi .tflite> app/src/main/assets/model

Susunan berkasnya (little endian):
    int   0x4E4D5031 ("1PMN")
    short jumlah tensor, lalu tiap tensor: short tinggi, lebar, kanal
    short jumlah operasi, lalu tiap operasi:
          byte jenis, langkah, isi tepi (1 = SAME), tinggi saringan, lebar saringan, 0
          short masuk1, masuk2 (-1 kalau tidak ada), keluar
          int   letak bobot, letak bias (-1 kalau tidak ada)
    short masukan, jumlah keluaran, lalu tiap keluaran
    int   jumlah bobot, lalu bobotnya sebagai float16
"""
import struct
import sys
from pathlib import Path

import numpy as np
import tflite

KONV, KONV_DALAM, PRELU, RELU, HSWISH, SIGMOID, TAMBAH, KALI, MAKS, RATA, LEBARKAN, BESARKAN, KONV_BALIK = range(13)
NAMA = {v: k for k, v in tflite.BuiltinOperator.__dict__.items() if isinstance(v, int)}
MODEL = {
    'cari': 'face_detection_short_range',
    'titik': 'face_landmark',
    'latar': 'selfie_segmentation',
}


def ubah(isi: bytes) -> bytes:
    m = tflite.Model.GetRootAsModel(isi, 0)
    g = m.Subgraphs(0)
    tensor = [g.Tensors(i) for i in range(g.TensorsLength())]
    sama = {}  # tensor yang cuma nama lain dari tensor lain (DEQUANTIZE, RESHAPE)

    def asal(i):
        while i in sama:
            i = sama[i]
        return i

    def data(i):
        t = tensor[asal(i)]
        jenis = {tflite.TensorType.FLOAT16: np.float16, tflite.TensorType.FLOAT32: np.float32, tflite.TensorType.INT32: np.int32}[t.Type()]
        return np.frombuffer(m.Buffers(t.Buffer()).DataAsNumpy().tobytes(), jenis).reshape(t.ShapeAsNumpy() if t.ShapeLength() else ())

    nomor, bentuk, operasi, bobot = {}, [], [], []
    panjang = 0

    def daftar(i):
        i = asal(i)
        if i not in nomor:
            s = [int(v) for v in tensor[i].ShapeAsNumpy()]
            nomor[i] = len(bentuk)
            bentuk.append(s[1:] if len(s) == 4 else [1, 1, int(np.prod(s))])
        return nomor[i]

    def simpan(a):
        nonlocal panjang
        a = np.asarray(a, np.float32).ravel()
        bobot.append(a)
        panjang += a.size
        return panjang - a.size

    keluaran = [g.Outputs(i) for i in range(g.OutputsLength())]
    for n in range(g.OperatorsLength()):
        o = g.Operators(n)
        kode = m.OperatorCodes(o.OpcodeIndex())
        nama = NAMA[max(kode.BuiltinCode(), kode.DeprecatedBuiltinCode())]
        masuk = [o.Inputs(i) for i in range(o.InputsLength())]
        keluar = o.Outputs(0)

        def pilihan(jenis):
            x = jenis()
            x.Init(o.BuiltinOptions().Bytes, o.BuiltinOptions().Pos)
            return x

        if nama in ('DEQUANTIZE', 'RESHAPE'):
            sama[keluar] = masuk[0]
            continue
        if nama == 'CONCATENATION':  # hanya penggabungan di ujung: cabangnya dijadikan keluaran sendiri-sendiri
            i = keluaran.index(keluar)
            keluaran[i:i + 1] = masuk
            continue
        langkah = tepi = kh = kw = 0
        w = b = -1
        dua = -1
        if nama in ('CONV_2D', 'DEPTHWISE_CONV_2D'):
            x = pilihan(tflite.Conv2DOptions if nama == 'CONV_2D' else tflite.DepthwiseConv2DOptions)
            assert x.FusedActivationFunction() == 0 and x.StrideW() == x.StrideH() and x.DilationWFactor() == 1
            f = data(masuk[1])
            jenis = KONV if nama == 'CONV_2D' else KONV_DALAM
            langkah, tepi, kh, kw = x.StrideW(), int(x.Padding() == 0), f.shape[1], f.shape[2]
            w = simpan(f.transpose(1, 2, 3, 0) if jenis == KONV else f)
            b = simpan(data(masuk[2]))
        elif nama == 'CUSTOM':
            assert kode.CustomCode() == b'Convolution2DTransposeBias'
            f = data(masuk[1])
            jenis, langkah, kh, kw = KONV_BALIK, 2, f.shape[1], f.shape[2]
            w, b = simpan(f.transpose(1, 2, 3, 0)), simpan(data(masuk[2]))
        elif nama == 'PRELU':
            jenis, w = PRELU, simpan(data(masuk[1]))
        elif nama in ('RELU', 'HARD_SWISH', 'LOGISTIC'):
            jenis = {'RELU': RELU, 'HARD_SWISH': HSWISH, 'LOGISTIC': SIGMOID}[nama]
        elif nama in ('ADD', 'MUL'):
            jenis, dua = (TAMBAH if nama == 'ADD' else KALI), daftar(masuk[1])
        elif nama in ('MAX_POOL_2D', 'AVERAGE_POOL_2D'):
            x = pilihan(tflite.Pool2DOptions)
            jenis, langkah, kh, kw = (MAKS if nama == 'MAX_POOL_2D' else RATA), x.StrideW(), x.FilterHeight(), x.FilterWidth()
            assert jenis == MAKS or [kh, kw] == bentuk[daftar(masuk[0])][:2]
            langkah, kh, kw = (langkah, kh, kw) if jenis == MAKS else (0, 0, 0)
        elif nama == 'PAD':
            p = data(masuk[1])
            assert p[:3].sum() == 0 and p[3][0] == 0
            jenis = LEBARKAN
        elif nama == 'RESIZE_BILINEAR':
            x = pilihan(tflite.ResizeBilinearOptions)
            assert x.HalfPixelCenters() and not x.AlignCorners()
            jenis = BESARKAN
        else:
            raise SystemExit(f'operasi {nama} belum dikenal')
        operasi.append(struct.pack('<6B3h2i', jenis, langkah, tepi, kh, kw, 0, daftar(masuk[0]), dua, daftar(keluar), w, b))

    semua = np.concatenate(bobot).astype('<f2')
    h = struct.pack('<Ih', 0x4E4D5031, len(bentuk)) + b''.join(struct.pack('<3h', *s) for s in bentuk)
    h += struct.pack('<h', len(operasi)) + b''.join(operasi)
    h += struct.pack('<2h', daftar(g.Inputs(0)), len(keluaran)) + b''.join(struct.pack('<h', daftar(i)) for i in keluaran)
    return h + struct.pack('<i', semua.size) + semua.tobytes()


if __name__ == '__main__':
    sumber, tujuan = Path(sys.argv[1]), Path(sys.argv[2])
    tujuan.mkdir(parents=True, exist_ok=True)
    for nama, berkas in MODEL.items():
        hasil = ubah((sumber / f'{berkas}.tflite').read_bytes())
        (tujuan / f'{nama}.bin').write_bytes(hasil)
        print(nama, len(hasil))
