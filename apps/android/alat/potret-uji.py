"""Potret karangan (bukan orang asli) untuk menguji pengubah muka dan untuk muka contoh di toko.

    python3 alat/potret-uji.py    (butuh cairocffi, numpy, opencv)

Hasilnya di `app/src/test/resources/muka`. Dua yang pertama juga jadi
`assets/wajah/{cowok,cewek}.bin`, lewat:

    ./gradlew :app:testDebugUnitTest --tests '*EmotTest*' -Dpm.contoh=$PWD/app/src/main/assets/wajah
"""
from pathlib import Path

import cairocffi as cairo
import cv2
import numpy as np

TUJUAN = Path(__file__).resolve().parent.parent / "app/src/test/resources/muka"
N=768
def h(c): return tuple(int(c[i:i+2],16)/255 for i in (0,2,4))
def potret(nama,kulit,rambut,latar,gaya,baju,kacamata=False,kumis=False):
    s=cairo.ImageSurface(cairo.FORMAT_RGB24,N,N); k=cairo.Context(s); k.scale(N/64,N/64)
    g=cairo.LinearGradient(0,0,64,64); g.add_color_stop_rgb(0,*[min(1,v*1.15) for v in h(latar)]); g.add_color_stop_rgb(1,*[v*.75 for v in h(latar)]); k.set_source(g); k.paint()
    k.set_source_rgb(*[v*.8 for v in h(latar)]); k.rectangle(3,6,14,30); k.fill()
    def el(x,y,rx,ry,c,a=1):
        k.save(); k.translate(x,y); k.scale(rx,ry); k.arc(0,0,1,0,7); k.restore()
        if isinstance(c,str): k.set_source_rgba(*h(c),a)
        else: k.set_source(c)
        k.fill()
    K=h(kulit)
    def shade(f): return ''.join('%02x'%int(max(0,min(255,v*255*f))) for v in K)
    if gaya=='panjang': el(32,34,24,33,rambut); k.rectangle(9,34,46,30); k.set_source_rgb(*h(rambut)); k.fill()
    if gaya=='hijab': el(32,34,25,33,rambut); el(32,66,31,22,rambut)
    if gaya!='hijab': k.rectangle(24,50,16,14); k.set_source_rgb(*h(shade(.8))); k.fill(); el(32,72,30,13,baju)
    if gaya=='pendek': el(32,24,21.5,20,rambut)
    if gaya=='panjang' or gaya=='pendek': el(12.4,36,2.6,5,shade(.85)); el(51.6,36,2.6,5,shade(.85))
    r=cairo.RadialGradient(28,30,4,32,38,30); r.add_color_stop_rgb(0,*[min(1,v*1.12) for v in K]); r.add_color_stop_rgb(.65,*K); r.add_color_stop_rgb(1,*[v*.62 for v in K])
    el(32,36,19.5,25,r)
    el(22,44,5,3.4,'d9685a',.22); el(42,44,5,3.4,'d9685a',.22)
    if gaya=='pendek':
        k.set_source_rgb(*h(rambut)); k.move_to(12,28); k.curve_to(14,12,26,10,34,11); k.curve_to(46,11,52,18,52,28); k.curve_to(47,20,42,19,38,20); k.curve_to(30,22,20,18,12,28); k.fill()
    if gaya=='panjang':
        k.set_source_rgb(*h(rambut)); k.move_to(11,44); k.curve_to(11,14,24,8,32,9); k.curve_to(42,8,53,14,53,44); k.curve_to(50,26,42,18,30,14); k.curve_to(24,20,14,26,11,44); k.fill()
    if gaya=='hijab':
        k.set_source_rgb(*[v*.86 for v in h(rambut)]); k.set_line_width(4); k.save(); k.translate(32,36); k.scale(20,25); k.arc(0,0,1,0,7); k.restore(); k.stroke()
        k.set_source_rgb(*[v*.7 for v in h(rambut)]); k.set_line_width(.7)
        for a in range(4): k.move_to(12+a*3,56+a); k.curve_to(24,66,40,64,54-a*2,50+a*3); k.stroke()
    for x in (24,40):
        el(x,32,5.6,3.8,shade(.86)); el(x,32,4.2,2.3,'fbf7f2'); el(x+.2,32,2.1,2.2,'4a2c1c'); el(x+.2,32,1.1,1.2,'100a08'); el(x-.5,31.2,.6,.6,'ffffff')
        k.set_source_rgb(*h('1d1210')); k.set_line_width(.9); k.move_to(x-4.3,31.6); k.curve_to(x-2,28.8,x+2,28.8,x+4.3,31.6); k.stroke()
        k.set_source_rgb(*h('2a1a14')); k.set_line_width(1.7); k.move_to(x-5,27); k.curve_to(x-2,24.6,x+2,24.6,x+5,26.6); k.stroke()
    k.set_source_rgba(*h(shade(.6)),.8); k.set_line_width(.8); k.move_to(30.5,33); k.curve_to(30.5,38,28,41,29,42.4); k.curve_to(31,44,33,44,35,42.4); k.stroke()
    el(30,42.6,.8,.5,shade(.4)); el(34,42.6,.8,.5,shade(.4))
    if kumis: el(32,46.2,6,1.2,'2a1a14',.75)
    k.set_source_rgb(*h('b5493f')); k.move_to(25.5,49.4); k.curve_to(29,47.6,30.5,48,32,48.6); k.curve_to(33.5,48,35,47.6,38.5,49.4); k.curve_to(35,53.6,29,53.6,25.5,49.4); k.fill()
    k.set_source_rgb(*h('6d221f')); k.set_line_width(.6); k.move_to(25.5,49.5); k.curve_to(30,50.6,34,50.6,38.5,49.5); k.stroke()
    if kacamata:
        k.set_source_rgb(*h('15131a')); k.set_line_width(1.1)
        for x in (24,40): k.rectangle(x-6.4,28,12.8,8.6); k.stroke()
        k.move_to(30.4,31); k.line_to(33.6,31); k.stroke()
    a=np.frombuffer(s.get_data(),np.uint8).reshape(N,N,4)[:,:,:3].copy()
    a=cv2.GaussianBlur(a,(0,0),2.2); rng=np.random.default_rng(3)
    a=np.clip(a.astype(np.int16)+rng.normal(0,5,a.shape).astype(np.int16),0,255).astype(np.uint8)
    cv2.imwrite(str(TUJUAN/f'{nama}.jpg'),cv2.resize(a,(512,512),interpolation=cv2.INTER_AREA),[cv2.IMWRITE_JPEG_QUALITY,90])
potret('1-pendek','c98d63','1b1412','8fa8b8','pendek','e8e8ee',kumis=True)
potret('2-hijab','e0ac86','7c9a8e','d8cfc0','hijab','7c9a8e')
potret('3-kacamata','8f5a3c','15100e','c9b27a','pendek','2f4a7a',kacamata=True)
potret('4-panjang','f0c4a2','3a2218','b9c7a0','panjang','a33b4a')
