import math
R=6371.0
LAT1,LAT2,LAT0,LON0=math.radians(38),math.radians(62),math.radians(50),math.radians(18)
n=math.log(math.cos(LAT1)/math.cos(LAT2))/math.log(math.tan(math.pi/4+LAT2/2)/math.tan(math.pi/4+LAT1/2))
F=math.cos(LAT1)*math.tan(math.pi/4+LAT1/2)**n/n
rho0=R*F/math.tan(math.pi/4+LAT0/2)**n
def P(lon,lat):
    la=math.radians(lat); lo=math.radians(lon)
    rho=R*F/math.tan(math.pi/4+la/2)**n
    th=n*(lo-LON0)
    return rho*math.sin(th), rho0-rho*math.cos(th)   # km, y hacia el norte
