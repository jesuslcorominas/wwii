import sys, itertools, math
# Machado et al. 2009, severity 1.0
M = {
 'normal': [[1,0,0],[0,1,0],[0,0,1]],
 'deuter': [[0.367322,0.860646,-0.227968],[0.280085,0.672501,0.047413],[-0.011820,0.042940,0.968881]],
 'protan': [[0.152286,1.052583,-0.204868],[0.114503,0.786281,0.099216],[-0.003882,-0.048116,1.051998]],
 'tritan': [[1.255528,-0.076749,-0.178779],[-0.078411,0.930809,0.147602],[0.004733,0.691367,0.303900]],
}
def hex2rgb(h): h=h.lstrip('#'); return [int(h[i:i+2],16)/255 for i in (0,2,4)]
def lin(c): return c/12.92 if c<=0.04045 else ((c+0.055)/1.055)**2.4
def delin(c): c=max(0,min(1,c)); return 12.92*c if c<=0.0031308 else 1.055*c**(1/2.4)-0.055
def sim(h,k):
    l=[lin(c) for c in hex2rgb(h)]; m=M[k]
    return [sum(m[i][j]*l[j] for j in range(3)) for i in range(3)]
def lab(l):
    X=0.4124*l[0]+0.3576*l[1]+0.1805*l[2]; Y=0.2126*l[0]+0.7152*l[1]+0.0722*l[2]; Z=0.0193*l[0]+0.1192*l[1]+0.9505*l[2]
    def f(t): return t**(1/3) if t>0.008856 else 7.787*t+16/116
    fx,fy,fz=f(X/0.95047),f(Y),f(Z/1.08883)
    return (116*fy-16,500*(fx-fy),200*(fy-fz)), Y
def contrast(y1,y2): a,b=max(y1,y2),min(y1,y2); return (a+0.05)/(b+0.05)
cols=dict(a.split('=') for a in sys.argv[1:])
for k in ('normal','deuter','protan','tritan'):
    print(f'--- {k}')
    L={n:lab([max(0,c) for c in sim(h,k)]) for n,h in cols.items()}
    for n,(lb,y) in L.items(): print(f'  {n:8s} L={lb[0]:5.1f} sim={"#"+"".join("%02x"%round(delin(c)*255) for c in sim(cols[n],k))}')
    for a,b in itertools.combinations(L,2):
        (la,ya),(lb,yb)=L[a],L[b]; dE=math.dist(la,lb)
        print(f'  {a}/{b}: dE={dE:5.1f} dL={abs(la[0]-lb[0]):5.1f} CR={contrast(ya,yb):.2f}')
