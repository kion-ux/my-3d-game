"""幕に映る傀儡たちの影 kuri_kage.png。python3 tools/yasha/kuri_kage.py"""
import os
import sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..'))
from nk.content import people as P
from nk.render import Cam
from PIL import Image
import numpy as np
P.load_content()
L=[('musha','',-20),('hana','',0),('kitsune','',-70),('okina','',-20),('oni','',0),('kuro','',0)]
C = dict(musha='musha_nagi@4', hana='hana_mai@22', kitsune='kitsune_tobi@14', okina='okina_suzu@16', oni='oni_uchi@6', kuro='kuri_ayatsuru@4')
out=Image.new('L',(288,64))
for i,(n,_,yaw) in enumerate(L):
    lk=P.compose('yasha_kugutsu_'+n,3,'homura'); s=lk['scale']; c,t=C[n].split('@')
    bg=((255,0,255),(255,0,255))
    im=P.person(lk,P.pose_of(c,float(t)),Cam(yaw,2,70 if s<1.2 else 84,(0,17*s if s<1.2 else 20,0),36),(192,256),ground=False,bg=bg)
    a=np.asarray(im.convert('RGB')).astype(int); m=(np.abs(a-[255,0,255]).sum(-1)>40)
    out.paste(Image.fromarray((m*255).astype(np.uint8)).resize((48,64),Image.LANCZOS),(48*i,0))
out.save(os.path.join(HERE, 'kuri_kage.png'))
