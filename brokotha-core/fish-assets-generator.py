import math, os, hashlib
from PIL import Image, ImageDraw, ImageFilter

ROOT=os.path.dirname(os.path.abspath(__file__))
BASE=os.path.join(ROOT,"src/main")
PREVIEW=os.path.join(ROOT,"intro-preview")
FISH=os.path.join(BASE,"assets/fish"); RES=os.path.join(BASE,"res")
os.makedirs(FISH,exist_ok=True)
SS=2
# palette matched to FishView.kt
BODY=(255,150,60); BELLY=(255,205,140); FIN=(230,90,40); TEAL=(20,140,150); DARK=(25,25,35)

def lerp(a,b,t): return tuple(int(a[i]+(b[i]-a[i])*t) for i in range(3))
def grad(w,h,top,bottom):
    col=Image.new("RGB",(1,h))
    col.putdata([lerp(top,bottom,y/max(1,h-1)) for y in range(h)])
    return col.resize((w,h))

def bez(p0,p1,p2,n=40):
    return [((1-t)**2*p0[0]+2*(1-t)*t*p1[0]+t*t*p2[0],(1-t)**2*p0[1]+2*(1-t)*t*p1[1]+t*t*p2[1]) for t in [i/n for i in range(n+1)]]

def draw_fish(S, phase, blink=0.0, mouth=0.3, excited=False):
    """phase 0..1 loop. Returns RGBA SxS transparent, fish facing right, centered."""
    W=S*SS
    im=Image.new("RGBA",(W,W),(0,0,0,0)); d=ImageDraw.Draw(im,"RGBA")
    wag=math.sin(phase*2*math.pi*2)          # 2 tail beats / loop
    wag2=math.sin(phase*2*math.pi*2-0.9)
    bob=math.sin(phase*2*math.pi)*0.022
    tilt=math.sin(phase*2*math.pi)*4.0
    cx,cy=W*0.50,W*(0.50+bob); L=W*0.78; H=L*0.52
    # work in local coords via transform
    ca,sa=math.cos(math.radians(tilt)),math.sin(math.radians(tilt))
    def T(x,y): return (cx+(x*ca-y*sa), cy+(x*sa+y*ca))
    def poly(pts,fill,outline=None,width=1):
        d.polygon([T(x,y) for x,y in pts],fill=fill,outline=outline,width=int(width*SS))
    def ellipse(box,fill,outline=None,width=1):
        # axis-aligned approx in local space: sample
        x0,y0,x1,y1=box; pts=[((x0+x1)/2+ (x1-x0)/2*math.cos(a),(y0+y1)/2+(y1-y0)/2*math.sin(a)) for a in [i*math.pi/36 for i in range(72)]]
        poly(pts,fill,outline,width)
    # tail fin (behind body), wagging
    tw=wag*H*0.34
    tail=bez((-L*0.30,0),(-L*0.52,-H*0.42+tw),(-L*0.60,-H*0.66+tw*1.25))+bez((-L*0.60,-H*0.66+tw*1.25),(-L*0.44,tw*0.7),(-L*0.60,H*0.66+tw*1.25))+bez((-L*0.60,H*0.66+tw*1.25),(-L*0.52,H*0.42+tw),(-L*0.30,0))
    poly(tail,FIN+(255,))
    # tail fin rays
    for f in (-0.5,-0.25,0,0.25,0.5):
        d.line([T(-L*0.33,0),T(-L*0.56,f*H*1.15+tw*1.15)],fill=(190,60,25,160),width=int(3*SS))
    # dorsal fin
    flap=math.sin(phase*2*math.pi*2+1.2)*H*0.05
    dorsal=bez((-L*0.18,-H*0.40),(-L*0.02,-H*0.78+flap),(L*0.20,-H*0.42))+bez((L*0.20,-H*0.42),(0,-H*0.34),(-L*0.18,-H*0.40))
    poly(dorsal,FIN+(255,))
    # body with vertical gradient via mask
    body_mask=Image.new("L",(W,W),0); md=ImageDraw.Draw(body_mask)
    bend=wag2*H*0.06
    body_pts=[]
    for i in range(73):
        a=i*math.pi/36; x=L*0.04+math.cos(a)*L*0.46; y=math.sin(a)*H*0.5
        y+=bend*max(0,-math.cos(a))  # rear bends with tail
        body_pts.append(T(x,y))
    md.polygon(body_pts,fill=255)
    g=grad(W,W,(255,178,92),(242,112,38)).convert("RGBA")
    im.paste(g,(0,0),body_mask); d=ImageDraw.Draw(im,"RGBA")
    # belly
    belly_mask=Image.new("L",(W,W),0); bd=ImageDraw.Draw(belly_mask)
    bd.polygon([T(L*0.06+math.cos(a)*L*0.38,H*0.20+math.sin(a)*H*0.30) for a in [i*math.pi/36 for i in range(72)]],fill=255)
    belly_mask=Image.composite(belly_mask,Image.new("L",(W,W),0),body_mask)
    im.paste(Image.new("RGBA",(W,W),BELLY+(235,)),(0,0),belly_mask); d=ImageDraw.Draw(im,"RGBA")
    # teal stripes clipped to body
    stripe=Image.new("RGBA",(W,W),(0,0,0,0)); sd=ImageDraw.Draw(stripe)
    for sx,sw in [(-L*0.16,L*0.075),(L*0.02,L*0.06)]:
        sd.polygon([T(sx-sw,-H*0.55),T(sx+sw,-H*0.55),T(sx+sw*0.4,H*0.55),T(sx-sw*1.4,H*0.55)],fill=TEAL+(225,))
    stripe.putalpha(Image.composite(stripe.split()[3],Image.new("L",(W,W),0),body_mask))
    im.alpha_composite(stripe); d=ImageDraw.Draw(im,"RGBA")
    # scales (arcs) clipped
    sc=Image.new("RGBA",(W,W),(0,0,0,0)); scd=ImageDraw.Draw(sc)
    r=L*0.055
    for row in range(5):
        for col in range(7):
            x=-L*0.28+col*r*1.55+(r*0.7 if row%2 else 0); y=-H*0.34+row*r*1.25
            p0=T(x-r,y-r); p1=T(x+r,y+r)
            scd.arc([p0,p1],20,160,fill=(215,95,30,110),width=int(2.5*SS))
    sc.putalpha(Image.composite(sc.split()[3],Image.new("L",(W,W),0),body_mask))
    im.alpha_composite(sc); d=ImageDraw.Draw(im,"RGBA")
    # gill curve
    gill=[T(L*0.27-(1-(i/11)**2)*L*0.045, (i/11)*H*0.34) for i in range(-11,12)]
    d.line(gill,fill=(200,85,30,255),width=int(4*SS))
    # pectoral fin flapping
    ff=math.sin(phase*2*math.pi*2+0.6)
    fin=bez((L*0.16,H*0.10),(L*0.02,H*0.34+ff*H*0.10),(-L*0.06,H*0.52+ff*H*0.14))+bez((-L*0.06,H*0.52+ff*H*0.14),(L*0.10,H*0.34),(L*0.20,H*0.22))
    poly(fin,FIN+(240,))
    # mouth (opens/closes)
    mo=mouth  # 0..1
    mx,my=L*0.485,H*0.10
    ellipse((mx-L*0.035,my-H*0.02-mo*H*0.075,mx+L*0.035,my+H*0.02+mo*H*0.075),(160,55,35,255))
    d.arc([T(L*0.40,-H*0.02),T(L*0.52,H*0.26)],-40,70,fill=(170,65,30,255),width=int(4*SS))
    # cheek blush
    ellipse((L*0.32,H*0.12,L*0.41,H*0.24),(255,150,140,255))
    # eye with blink
    ex,ey,er=L*0.33,-H*0.16,L*0.075
    open_h=max(0.06,1-blink)
    ellipse((ex-er,ey-er*open_h,ex+er,ey+er*open_h),(255,255,255,255))
    if blink<0.85:
        look=math.sin(phase*2*math.pi)*er*0.18
        ellipse((ex-er*0.55+look,ey-er*0.62*open_h,ex+er*0.55+look,ey+er*0.62*open_h),DARK+(255,))
        ellipse((ex-er*0.05+look,ey-er*0.45,ex+er*0.38+look,ey-er*0.05),(255,255,255,255))
    else:
        d.line([T(ex-er,ey),T(ex+er,ey)],fill=DARK+(255,),width=int(5*SS))
    # top highlight
    hl=Image.new("RGBA",(W,W),(0,0,0,0)); hd=ImageDraw.Draw(hl)
    hd.polygon([T(L*0.02+math.cos(a)*L*0.34,-H*0.26+math.sin(a)*H*0.16) for a in [i*math.pi/36 for i in range(72)]],fill=(255,255,255,55))
    hl.putalpha(Image.composite(hl.split()[3],Image.new("L",(W,W),0),body_mask))
    hl=hl.filter(ImageFilter.GaussianBlur(3*SS)); im.alpha_composite(hl)
    return im.resize((S,S),Image.LANCZOS)

def bubbles(d,W,phase,count=9,seed=7):
    for i in range(count):
        # each bubble rises over loop, staggered; wraps -> continuous
        p=(phase+ i/count)%1.0
        x=W*(0.86-0.10*math.sin(i*2.3)) + math.sin(p*9+i)*W*0.012
        y=W*(0.62-p*0.52)
        r=W*(0.012+0.020*((i*37)%10)/10)*(0.6+0.4*p)
        a=int(200*(1-p*0.5))
        d.ellipse([x-r,y-r,x+r,y+r],outline=(190,235,255,a),width=max(2,int(W*0.004)))
        d.ellipse([x-r*0.45,y-r*0.55,x-r*0.05,y-r*0.15],fill=(255,255,255,int(a*0.8)))

def seaweed(d,W,H,phase):
    for i in range(7):
        x=W*(0.06+i*0.145); hgt=H*(0.16+0.07*((i*53)%10)/10)
        pts=[]
        for j in range(21):
            t=j/20; pts.append((x+math.sin(t*4+phase*2*math.pi+i)*W*0.018*t, H-t*hgt))
        d.line(pts,fill=(40,170,120,150),width=max(3,int(W*0.012)),joint="curve")

# ---- 48-frame intro sequence, 512x512 transparent ----
N=48; S=512; hashes=[]
for i in range(N):
    ph=i/N
    # blink: closed around frames 14-16 and 38-40 (smooth)
    blink=0.0
    for c in (15,39):
        dist=min(abs(i-c),N-abs(i-c)); blink=max(blink, max(0.0,1-dist/2.0))
    mouth=0.25+0.65*max(0,math.sin(ph*2*math.pi*3))  # talking-ish puffs
    frame=draw_fish(S,ph,blink=blink,mouth=mouth)
    # bubbles + seaweed layer (behind? bubbles front-top, weed behind -> composite order: weed, fish, bubbles)
    base=Image.new("RGBA",(S,S),(0,0,0,0)); bd=ImageDraw.Draw(base,"RGBA")
    seaweed(bd,S,S,ph); base.alpha_composite(frame)
    bd=ImageDraw.Draw(base,"RGBA"); bubbles(bd,S,ph)
    p=os.path.join(FISH,f"fish_frame_{i:03d}.png"); base.save(p,optimize=True)
    hashes.append(hashlib.md5(open(p,'rb').read()).hexdigest())
print("frames",N,"unique",len(set(hashes)))

# contact sheet for QA — preview folder-e, APK asset-e NA (614 KB bache)
sheet=Image.new("RGBA",(512*6//2,512*4//2),(18,90,110,255))
for i in range(24):
    fr=Image.open(os.path.join(FISH,f"fish_frame_{i*2:03d}.png")).resize((256,256))
    sheet.alpha_composite(fr,((i%6)*256,(i//6)*256))
os.makedirs(PREVIEW,exist_ok=True)
sheet.convert("RGB").save(os.path.join(PREVIEW,"fish_contact_sheet.png"),optimize=True)

# ---- icon ----
def icon(S,pad_ratio=0.10,bg=True):
    W=S*SS
    if bg:
        im=grad(W,W,(24,150,170),(10,70,110)).convert("RGBA")
        d=ImageDraw.Draw(im,"RGBA")
        # light rays / circles
        ov=Image.new("RGBA",(W,W),(0,0,0,0)); od=ImageDraw.Draw(ov)
        for i,r in enumerate([0.85,0.65,0.45]):
            od.ellipse([W*(0.5-r/2),W*(0.5-r/2),W*(0.5+r/2),W*(0.5+r/2)],outline=(255,255,255,40),width=int(6*SS))
        im.alpha_composite(ov); d=ImageDraw.Draw(im,"RGBA")
        seaweed(d,W,W,0.15)
    else:
        im=Image.new("RGBA",(W,W),(0,0,0,0)); d=ImageDraw.Draw(im,"RGBA")
    fish=draw_fish(int(W*(1-2*pad_ratio)),0.08,blink=0,mouth=0.45)
    im.alpha_composite(fish,(int(W*pad_ratio),int(W*pad_ratio)))
    d=ImageDraw.Draw(im,"RGBA"); bubbles(d,W,0.2,count=6)
    return im.resize((S,S),Image.LANCZOS)

for name,size in [("mipmap-mdpi",48),("mipmap-hdpi",72),("mipmap-xhdpi",96),("mipmap-xxhdpi",144),("mipmap-xxxhdpi",192)]:
    os.makedirs(os.path.join(RES,name),exist_ok=True)
    icon(size).save(os.path.join(RES,name,"ic_launcher.png"),optimize=True)
    icon(size).save(os.path.join(RES,name,"ic_launcher_round.png"),optimize=True)
os.makedirs(os.path.join(RES,"drawable-nodpi"),exist_ok=True)
icon(512).save(os.path.join(RES,"drawable-nodpi","ic_launcher_playstore_512.png"),optimize=True)
icon(432,pad_ratio=0.18,bg=False).save(os.path.join(RES,"drawable-nodpi","ic_launcher_foreground.png"),optimize=True)
# adaptive background 432
bgim=grad(432,432,(24,150,170),(10,70,110)).convert("RGBA")
d=ImageDraw.Draw(bgim,"RGBA")
ov=Image.new("RGBA",(432,432),(0,0,0,0)); od=ImageDraw.Draw(ov)
for r in (0.85,0.65,0.45): od.ellipse([432*(0.5-r/2),432*(0.5-r/2),432*(0.5+r/2),432*(0.5+r/2)],outline=(255,255,255,40),width=6)
bgim.alpha_composite(ov)
bgim.save(os.path.join(RES,"drawable-nodpi","ic_launcher_background.png"),optimize=True)

# ---- splash 1080x1920 + 720x1280 ----
def splash(W,H):
    im=grad(W,H,(28,165,185),(8,60,100)).convert("RGBA"); d=ImageDraw.Draw(im,"RGBA")
    ov=Image.new("RGBA",(W,H),(0,0,0,0)); od=ImageDraw.Draw(ov)
    for i in range(5):
        x=W*(0.1+i*0.2); od.polygon([(x,0),(x+W*0.07,0),(x+W*0.22,H*0.7),(x+W*0.05,H*0.7)],fill=(255,255,255,22))
    im.alpha_composite(ov); d=ImageDraw.Draw(im,"RGBA")
    seaweed(d,W,H,0.3)
    # sand
    d.ellipse([-W*0.2,H*0.90,W*1.2,H*1.15],fill=(238,214,160,255))
    fish=draw_fish(int(W*0.86),0.08,blink=0,mouth=0.5)
    im.alpha_composite(fish,(int(W*0.07),int(H*0.30)))
    d=ImageDraw.Draw(im,"RGBA"); bubbles(d,W,0.25,count=14)
    # VOXA text (default bitmap scaled via large font fallback)
    try:
        from PIL import ImageFont
        font=ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",int(W*0.16))
        font2=ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",int(W*0.045))
    except Exception:
        font=font2=None
    d.text((W/2,H*0.68),"VOXA",font=font,fill=(255,255,255,255),anchor="mm",stroke_width=int(W*0.006),stroke_fill=(8,70,100,255))
    d.text((W/2,H*0.75),"Bangla Voice Agent",font=font2,fill=(220,245,255,255),anchor="mm")
    return im
splash(1080,1920).convert("RGB").save(os.path.join(RES,"drawable-nodpi","splash_1080x1920.png"),optimize=True)
splash(720,1280).convert("RGB").save(os.path.join(RES,"drawable-nodpi","splash.png"),optimize=True)
print("done")
