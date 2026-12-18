"""Paint the Jianghan board at 2x. Run from project root with numpy, OpenCV, scipy and Pillow."""
import math
import random

import cv2
import numpy as np
from PIL import Image, ImageDraw
from scipy.interpolate import make_interp_spline

random.seed(671)
r = random.uniform
rng = np.random.default_rng(123)
W, H = 2400, 1500
cities = [(704,570),(1150,544),(1690,600),(1110,810),(756,960),(1620,962)]
roads = [
    [(704,570),(828,542),(950,574),(1030,542),(1150,544)],
    [(1150,544),(1290,517),(1400,554),(1550,515),(1690,600)],
    [(704,570),(753,620),(830,652),(860,728),(960,750),(1110,810)],
    [(1150,544),(1115,597),(1132,688),(1110,810)],
    [(1690,600),(1515,661),(1470,732),(1300,792),(1110,810)],
    [(756,960),(866,936),(971,862),(1110,810)],
    [(1110,810),(1260,874),(1440,897),(1540,951),(1620,962)],
    [(704,570),(602,658),(610,774),(696,866),(756,960)],
    [(1690,600),(1740,698),(1733,805),(1678,870),(1620,962)],
    [(756,960),(922,1020),(1100,1002),(1330,1032),(1486,1014),(1620,962)],
]
rivers = [
    (64,[(-40,520),(324,624),(490,617),(598,686),(770,705),(935,633),(1065,655),
         (1220,637),(1335,672),(1375,757),(1368,864),(1320,961),(1350,1030),
         (1530,1090),(1780,1060),(2100,1165),(2450,1090)]),
    (35,[(1360,720),(1465,698),(1550,745),(1770,757),(1900,690),(2080,716),(2440,592)]),
    (27,[(935,640),(950,513),(1014,410),(953,297),(994,130),(879,-40)]),
    (26,[(1360,1045),(1164,1100),(874,1080),(460,1185),(240,1520)])
]


def curve(points):
    a = make_interp_spline(range(len(points)),points,k=2)(np.linspace(0,len(points)-1,1000))
    return (a*2).astype('int32')


def noise(width, height=None):
    lattice = rng.standard_normal((max(2,int(H/(height or width*.6))),max(2,int(W/width))),dtype='f')
    return cv2.resize(lattice,(W*2,H*2),interpolation=cv2.INTER_CUBIC)


def clip(a):
    return np.clip(a,0,1)


def mix(a,b,w):
    w = w[...,None]
    return np.asarray(a,'f')*(1-w)+np.asarray(b,'f')*w


def distance(mask):
    return cv2.distanceTransform(255-mask,cv2.DIST_L2,5)/2


def paint():
    y,x = np.mgrid[0:H*2,0:W*2].astype('f')/2
    paths = np.zeros(x.shape,'uint8')
    for path in roads:
        cv2.polylines(paths,[curve(path)],False,255,2)
    path_dist = distance(paths)
    clear = path_dist.copy()
    for cx,cy in cities:
        clear = np.minimum(clear,np.hypot(x-cx,(y-cy)*1.5)-68)
    river = paths*0
    for width,pts in rivers:
        cv2.polylines(river,[curve(pts)],False,255,width*2)
    shore = distance(river)-distance(255-river)
    shore += noise(36)*3+noise(12)*1.5+noise(4)*.8+noise(1)*.35
    # Ridges rise toward the edges of the basin, leaving passes for the roads.
    envelope = np.zeros_like(x)
    for cx,cy,sx,sy,h in [
        (325,434,300,180,225),(510,569,116,81,138),(750,380,180,94,154),
        (1050,313,300,100,155),(1420,465,198,101,191),(1750,337,220,125,175),
        (1923,588,124,138,168),(1980,925,247,145,224),(1664,1215,230,98,153),
        (1520,881,73,62,78),(1044,1129,198,86,100),(487,989,205,141,199),
        (680,846,94,57,78),(970,815,64,46,51),(813,490,90,49,64),
        (194,1211,206,245,182),(2130,370,190,111,170),(1485,150,350,149,146),
        (813,1410,560,115,115),(2000,1440,412,161,195)
    ]:
        envelope = np.maximum(envelope,h*np.exp(-((x-cx)/sx)**2-((y-cy)/sy)**2))
    envelope *= clip((shore-4)/43)*clip((clear-2)/55)
    ridges = np.zeros_like(x)
    for s,a in [(78,.53),(39,.27),(18,.14),(9,.07),(4,.033),(2,.013)]:
        ridges += a*(1-abs(noise(s))*.68)
    elevation = envelope*clip(ridges)**1.6
    elevation = cv2.GaussianBlur(elevation,(5,5),1.1)
    # Two-tone mineral washes and dry brush texture.
    fine = noise(1.2)
    wash = noise(120)*.18+noise(44)*.14+noise(16)*.08+noise(5)*.06+fine*.04
    earth = mix([106,149,102],[232,209,130],clip(.51+wash))
    earth = mix(earth,[90,133,90],clip(envelope/65+noise(17)*.12))
    earth = mix(earth,[246,220,162],clip(1.1-shore/8)*.86)
    trail = path_dist+noise(7)*.45+fine*.25
    earth = mix(earth,[137,99,51],clip(4-trail)*.7)
    earth = mix(earth,[255,226,155],clip(3-trail)*.98)
    water = mix([46,132,144],[131,212,187],clip(.85+shore/28+wash*.48))
    water = mix(water,[244,247,199],clip(1-abs(shore+1)*.45))
    water += (noise(11,1.2)*6+fine*2)[...,None]
    earth = mix(earth,water,clip(1-shore))
    del water,trail,river,paths
    dy,dx = np.gradient(elevation*2)
    light = (dx*.86+dy*.26+.51)/np.sqrt(1+dx**2+dy**2)
    rock = mix([24,62,66],[98,139,118],clip(light*.94+.32))
    rock = mix(rock,[226,217,158],clip((light-.57)*2.8+wash*.52))
    rock = mix(rock,[62,99,97],clip(.25-light)*.42)
    rock += (noise(4,13)*7+wash*12)[...,None]
    earth = mix(earth,rock,clip(elevation/19))
    earth += (fine*6+noise(4,2)*4+noise(19,5)*2)[...,None]
    # Project vertical columns front-to-back, keeping their visible leading edge.
    ground = np.maximum.accumulate((y-elevation)[::-1]*-1,axis=0)[::-1]*-1
    indices = np.empty_like(y)
    for col in range(x.shape[1]):
        indices[:,col] = np.interp(y[:,0],ground[:,col],y[:,0]*2)
    ground = cv2.remap(earth,x*2,indices,cv2.INTER_LINEAR)
    img = Image.fromarray(np.uint8(np.clip(ground,0,255)))
    brush = ImageDraw.Draw(img,'RGBA')
    forest = noise(54)+noise(15)*.64+envelope/84
    # Tiny brush strokes break up still water.
    for _ in range(230000):
        i,j = int(r(0,H*2)),int(r(0,W*2))
        if shore[i,j]<-1:
            brush.line((j,i,j+r(2,23),i+r(-1,1)),(242,250,209,int(r(30,147))),int(r(1,3)))
    # Paddies in patches close to towns.
    for cx,cy in cities:
        for _ in range(19):
            u,v = int(cx*2+r(-360,360)),int(cy*2+r(-184,184))
            if clear[v,u]<24 or elevation[v,u]>1 or shore[v,u]<24: continue
            for a in range(3):
                for b in range(3):
                    f,g = u+a*30+b*20,v-a*14+b*10
                    if shore[g,f]<10 or clear[g,f]<10: continue
                    color = random.choice([(220,189,82),(241,210,121),(168,181,76),(153,171,74)])
                    brush.polygon([(f,g),(f+28,g-13),(f+46,g-4),(f+18,g+9)],(*color,143),(110,114,63,100))
                    for k in range(3):
                        brush.line((f+k*5,g+k*2,f+k*5+27,g+k*2-13),(255,241,161,80))
    # Small timber crossings aligned to the route, with dark pilings and light rails.
    for path in roads:
        samples = curve(path)
        wet = shore[tuple(samples.T[::-1])]<0
        if not wet.any(): continue
        a,b = np.flatnonzero(wet)[[0,-1]]
        p,q = samples[a].astype(float),samples[b].astype(float)
        d = (q-p)/max(np.linalg.norm(q-p),1)
        n = np.array([-d[1],d[0]])
        p,q = p-10*d,q+10*d
        for z,color,size in [(5,'#473e2a',23),(0,'#604632',23),(0,'#c59b5f',17)]:
            brush.line([tuple(p+[0,z]),tuple(q+[0,z])],color,size)
        for k in np.arange(0,np.linalg.norm(q-p),5):
            c = p+k*d
            brush.line([tuple(c-9*n),tuple(c+9*n)],'#876642',1)
            if k%20==0:
                for side in [-9,9]:
                    f,g = c+side*n
                    brush.rectangle((f-2,g-9,f+2,g+2),'#553828')
                    brush.line((f-2,g-9,f+2,g-9),'#f4d498',2)
        for side in [-9,9]:
            brush.line([tuple(z+side*n-[0,6]) for z in [p,q]],'#efc780',2)
    # Groups of cypress and deciduous trees in five pigment variations.
    for v,u in sorted(zip(rng.integers(0,H*2,182000),rng.integers(0,W*2,182000))):
        if shore[v,u]<2 or clear[v,u]<7 or forest[v,u]<r(-.6,2.9): continue
        e = elevation[v,u]
        if e>9 and (abs(dx[v,u])>.83 or abs(dy[v,u])>.78): continue
        j = v-int(e*2)
        if j<1 or abs(indices[j,u]-v)>8: continue
        tree(brush,int(u),int(j),r(6,17)*(1 if e<6 else .63))
    # Veils of cloud gather against the escarpments.
    fog = clip((noise(230,46)+noise(110,17)*.5+noise(49,10)*.22-.01)*.42)
    fog *= clip(envelope/93+.06)
    fog += .18*clip(envelope/85)
    fog += clip((abs(x-W/2)-865)/390)+clip((abs(y-H/2)-522)/340)
    result = mix(np.asarray(img),[242,241,212],clip(fog)*.83)
    result += fine[...,None]*3
    Image.fromarray(np.uint8(np.clip(result,0,255))).save('public/valley.webp',quality=91)


def tree(brush,x,y,s):
    def dot(a,b,w,h,c):
        brush.ellipse((a-w,b-h,a+w,b+h),c)
    dot(x+3,y,s*.83,s*.29,(30,51,37,96))
    brush.line((x,y,x,y-s),'#4c4732',2)
    pine = r(0,1)<.46
    dark,mid,high = random.choice([
        ('#203e38','#36624a','#81a54d'),('#28473e','#416e4f','#97b45d'),
        ('#3d5736','#708439','#cbc15c'),('#264949','#447359','#7c9f66'),
        ('#1f4136','#29604b','#619153'),('#314738','#567c3c','#a4b953')])
    if not pine and r(0,1)<.035: dark,mid,high='#734730','#bd7039','#f4b14e'
    if pine:
        for k in range(3):
            w,h = s*(.56-.12*k),y-s*(.25+.37*k)
            brush.polygon([(x-w,h),(x,h-.92*s),(x+w,h),(x,h+.12*s)],dark)
            brush.polygon([(x-w,h-2),(x,h-.92*s),(x+1,h-s*.24)],mid)
            brush.line((x-w,h-2,x,h-.92*s),high)
    else:
        for k in range(4):
            a,b = x+r(-.35,.35)*s,y-s*(.49+k*.19)
            dot(a,b,s*.44,s*.45,dark)
            dot(a-1,b-2,s*.38,s*.36,mid)
            dot(a-s*.19,b-s*.3,s*.22,s*.11,high)


if __name__ == '__main__':
    paint()
