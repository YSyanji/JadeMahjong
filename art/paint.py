"""Draw the two furniture materials and 35 mahjong skins in pixel coordinates."""
from pathlib import Path
from PIL import Image,ImageDraw,ImageFont
import random,math
out=Path(__file__).resolve().parents[1]/"resources/assets/jade_mahjong/textures/item"
out.mkdir(parents=True,exist_ok=True)
random.seed(26)
gold='#efc470'
green='#00614c'
blue='#122b55'
red='#be1f27'
cream='#fff7dd'
def grain(img,rect,rgb,wood=False):
    x,y,w,h=rect
    for j in range(h):
        v=random.randint(-9,9) if wood else 0
        for i in range(w):
            noise=random.randint(-5,5)+v
            if wood:noise+=math.sin(i/10+j)*6
            img.putpixel((x+i,y+j),tuple(int(a+noise) for a in rgb))

def knot(d,x,y,r,c):
    for i,j in [(1,0),(0,1),(-1,0),(0,-1)]:
        a=x+i*r;b=y+j*r
        d.rectangle((a-r,b-r,a+r,b+r),outline=c,width=max(1,r//4))
    d.polygon([(x,y-r),(x+r,y),(x,y+r),(x-r,y)],fill=c)

wood=Image.new('RGB',(256,256),'#331616')
d=ImageDraw.Draw(wood)
grain(wood,(0,0,128,128),(13,92,75))
for i in (3,6):
    d.rectangle((i,i,127-i,127-i),outline='#51ab86' if i==3 else '#184e43')
for x in [10,117]:
    for y in [10,117]:knot(d,x,y,3,'#e3bd79')
for r in (14,16):d.ellipse((64-r,64-r,64+r,64+r),outline='#3c9978')
knot(d,64,64,5,'#46a385')
for i,color in enumerate([(101,44,26),(60,25,21),(147,66,31),(211,150,61)]):
    grain(wood,(128,32*i,128,32),color,True)
grain(wood,(0,128,128,64),(12,69,61))
for x in range(5,128,16):
    for y in range(133,192,16):knot(d,x,y,2,'#19745e')
grain(wood,(0,192,128,64),(138,32,32))
grain(wood,(128,128,128,128),(78,29,17),True)
for a in [132,138]:d.rectangle((a,a,383-a,383-a),outline=gold,width=2)
for r in (37,42):d.ellipse((192-r,192-r,192+r,192+r),outline=gold,width=3)
knot(d,192,192,13,gold)
wood.save(out/'rosewood.png')
layouts=[[(0,0)],[(0,-1),(0,1)],[(-1,-1),(0,0),(1,1)],
         [(-1,-1),(1,-1),(-1,1),(1,1)]]
layouts+=[layouts[3]+[(0,0)],[(x,y) for y in [-1,0,1] for x in [-1,1]]]
layouts+=[[(-1,-1),(0,-.66),(1,-.32),(-1,.36),(1,.36),(-1,1),(1,1)],
          [(x,y) for y in [-1,-.33,.33,1] for x in [-1,1]],[(x,y) for y in [-1,0,1] for x in [-1,0,1]]]
def char(s,x,y,size,c):
    font=ImageFont.truetype('C:/Windows/Fonts/simkai.ttf',size)
    a,b,r,t=d.textbbox((0,0),s,font=font)
    d.text((x-(a+r)/2,y-(b+t)/2),s,font=font,fill=c,stroke_width=1)
for t in range(35):
    tex=Image.new('RGB',(128,128),cream)
    d=ImageDraw.Draw(tex)
    for i,col in enumerate([cream,'#dbc49f','#025745','#08846b',gold,'#f9e9c7']):
        d.rectangle((i*20,104,i*20+19,127),fill=col)
    grain(tex,(64,0,64,96),(11,115,91))
    for i,c in [(2,'#104339'),(5,gold)]:d.rectangle((64+i,i,127-i,95-i),outline=c,width=2)
    knot(d,96,48,9,gold)
    d.rectangle((0,0,63,95),outline='#f7e6c9',width=2)
    if t<9:
        char('一二三四五六七八九'[t],32,22,44,blue)
        char('萬',32,67,46,red)
    elif t<27:
        n=t%9+1
        for j,(a,b) in enumerate(layouts[n-1]):
            x=32+round(a*(19 if n==9 else 15));y=48+round(28*b)
            c=([green,red,blue][j%3] if n<4 else red if n==5 and j==4 or n==7 and j<3 else [blue,red,green][int(b+1)] if n==9 else green if n>=4 and t>=18 else blue)
            if t<18:
                r=26 if n==1 else 13 if n<=4 else 9
                for size,col in [(r,c),(r*.72,cream),(r*.53,c),(r*.23,cream)]:
                    k=int(size);d.ellipse((x-k,y-k,x+k,y+k),fill=col)
                if n==1:knot(d,x,y,5,red)
            elif n==1:
                d.polygon([(8,21),(30,25),(48,44),(50,82),(32,63),(16,67),(20,50),(12,38)],fill=green)
                d.polygon([(17,32),(44,52),(42,66),(25,46)],fill=blue)
                d.ellipse((12,11,32,31),fill=red);d.ellipse((15,17,19,21),fill=cream)
                d.polygon([(13,20),(13,28),(3,24)],fill=gold)
                d.line((27,56,19,79,10,79),fill=red,width=3)
            else:
                h=10 if n>=6 else 14
                d.rectangle((x-4,y-h,x+4,y+h),fill=c)
                for k in [-h,0,h]:d.rectangle((x-6,y+k-1,x+6,y+k+1),fill=c)
                d.line((x-2,y-h+2,x-2,y-2),fill='#b6dc95',width=2)
    elif t<33:char('東南西北中發'[t-27],32,48,58,red if t==31 else green if t==32 else blue)
    elif t==33:
        for k in (7,12):d.rectangle((k,k,63-k,95-k),outline=blue,width=3)
    tex.save(out/f'tile_{t}.png')
