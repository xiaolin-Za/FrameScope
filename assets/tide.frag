#version 300 es
precision highp float;
uniform float phase;
uniform int quality;

uniform float motion;
float depth;
uniform vec2 size;
out vec4 color;
const float PI=3.14159265;
const vec3 sun=vec3(-.441,.152,-.8845);
float tm;
mat2 rot(float a){float c=cos(a),s=sin(a);return mat2(c,s,-s,c);}
float hash(vec2 a){
 vec3 p=fract(a.xyx*vec3(.1031,.103,.0973));
 p+=dot(p,p.yzx+33.33);
 return fract((p.x+p.y)*p.z);
}
float noise(vec2 p){
 vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}
float fb(vec2 p){
 float a=0.,w=.5;
 for(int i=0;i<5;i++){a+=noise(p)*w;p=mat2(1.6,-1.2,1.2,1.6)*p+2.1;w*=.51;}
 return a;
}
vec3 sky(vec3 d){
 float y=max(d.y,0.),s=clamp(dot(d,sun),0.,1.);
 vec3 haze=mix(vec3(.73,.51,.43),vec3(2.4,1.04,.45),pow(s,7.));
 vec3 col=mix(haze,vec3(.046,.145,.245),smoothstep(.0,.59,y));
 col+=vec3(.12,.10,.09)*exp(-abs(y-.3)*7.);
 // A distant moon with a thin atmospheric rim.
 vec3 m=normalize(vec3(.55,.37,-1.));
 vec3 delta=d-m;float r=length(delta)/.163;
 if(r<1.02){
  vec3 n=normalize(delta/.163-m*sqrt(max(0.,1.-r*r)));
  float a=max(0.,dot(n,normalize(vec3(-1.,.1,.3))));
  float bands=fb(vec2(n.x,n.y*8.+2.*n.x)*3.);
  vec3 moon=vec3(.075,.16,.222)+vec3(.75,.53,.35)*a*bands+vec3(.85,.56,.44)*pow(min(r,1.),12.)*(.25+a);
  col=mix(col,moon,(1.-smoothstep(.99,1.,r))*.76);
 }
 vec2 uv=d.xz/(.07+y)*vec2(.81,3.)+vec2(tm*.016,3.);
 float cloud=smoothstep(.435,.75,fb(uv+1.6*noise(uv*1.3)));
 col=mix(col,mix(vec3(.28,.28,.35),vec3(1.74,.72,.36),s*s)*(.52+.6*fb(uv*3.)),cloud*.82*smoothstep(.02,.145,y));
 col+=vec3(1.,.48,.16)*(.52*pow(s,16.)+1.1*pow(s,220.)+12.*smoothstep(.99937,.99951,s));
 return col;
}
float rect(vec2 p,vec2 b){vec2 d=abs(p)-b;return length(max(d,0.))+min(max(d.x,d.y),0.);}
vec2 nearer(vec2 a,vec2 b){return a.x<b.x?a:b;}
vec2 world(vec3 p){
 vec3 q=p-vec3(0,6.1,0);
 q.yz=rot(.115)*q.yz;
 float radial=length(q.xy);
 vec2 shell=vec2(radial-7.8,q.z);
 vec2 hit=vec2(rect(shell,vec2(.51,.86))-.075,1.);
 if(abs(shell.x)<2.4 && abs(q.z)<2.6){
  // Segmented armor and a rotating inner stator.
  float a=atan(q.y,q.x);
  hit=nearer(hit,vec2(rect(vec2(radial-8.98,abs(q.z)-.76),vec2(.029,.042)),5.));
  hit=nearer(hit,vec2(rect(vec2(radial-8.83,abs(q.z)-.77),vec2(.032,.034)),3.));
  hit=nearer(hit,vec2(max(rect(vec2(radial-8.59,abs(q.z)-.74),vec2(.43,.065)),(abs(fract(a*15.27887+.5)-.5)-.09)*.4),1.));
  hit=nearer(hit,vec2(rect(vec2(radial-7.31,abs(q.z)-1.28),vec2(.021,.04)),3.));
  float discrete=abs(fract(a*30.55775)-.5);
  hit=nearer(hit,vec2(max(rect(vec2(radial-7.77,abs(q.z)-1.255),vec2(.15,.055)),(discrete-.24)*.20),1.));
  vec2 u=vec2(radial-7.98,abs(q.z)-.97);
  float arc=abs(fract(a*7.639437+.5)-.5);
  hit=nearer(hit,vec2(max(rect(u,vec2(.63,.24))-.055,(arc-.435)*.88),2.));
  hit=nearer(hit,vec2(rect(vec2(radial-7.07,abs(q.z)-.69),vec2(.077,.104))-.014,3.));
  float slot=abs(fract(a*15.27887+tm*.28)-.5);
  hit=nearer(hit,vec2(max(rect(vec2(radial-6.83,q.z),vec2(.136,.41)),(slot-.355)*.41),4.));
  hit=nearer(hit,vec2(max(rect(vec2(radial-8.58,q.z),vec2(.37,1.49))-.04,(abs(fract(a*2.546479+.5)-.5)-.058)*2.8),5.));
 }
 // Freight pylons and their cantilevered observation decks.
 vec3 b=vec3(abs(p.x)-7.65,p.y,p.z);float side=p.x<0.?1.:0.;
 float w=max(abs(b.x)*.92,abs(b.z)*.83);
 hit=nearer(hit,vec2(max(w-(1.25-.09*p.y),p.y-6.),6.));
 hit=nearer(hit,vec2(max(w-1.6,abs(p.y-1.6)-.41),5.));
 vec3 t=vec3(abs(p.x)-12.8,p.y,p.z-3.8+side*8.);
 float d=max(abs(t.x),abs(t.z));float height=8.+4.*side;
 hit=nearer(hit,vec2(max(d-.61,p.y-height),6.));
 hit=nearer(hit,vec2(max(max(d-.78,abs(fract(p.y*1.6)-.5)*.60-.043),p.y-height),5.));
 hit=nearer(hit,vec2(max(max(abs(abs(t.x)-.64),abs(abs(t.z)-.64))-.048,p.y-height),2.));
 hit=nearer(hit,vec2(max(d-1.02,abs(p.y-height+.52)-.16),5.));
 hit=nearer(hit,vec2(max(d-.048,p.y-height-2.2),7.));
 // Modular dry docks with tapered cranes, containers, and marker strips.
 vec3 dock=vec3(abs(p.x)-9.85,p.y,p.z-4.15);
 hit=nearer(hit,vec2(max(rect(dock.xz,vec2(3.,1.8)),abs(p.y-.56)-.24),1.));
 hit=nearer(hit,vec2(max(rect(dock.xz,vec2(3.04,1.83)),abs(p.y-.49)-.026),3.));
 vec2 cell=abs(fract(dock.xz*vec2(1.55,1.2))-.5);
 float ht=.98+.43*hash(floor(dock.xz*vec2(1.55,1.2)));
 hit=nearer(hit,vec2(max(max(rect(dock.xz,vec2(2.75,1.56)),(max(cell.x,cell.y)-.45)*.55),p.y-ht),2.));
 hit=nearer(hit,vec2(max(rect(dock.xz,vec2(.16,.16)),p.y-4.52),2.));
 hit=nearer(hit,vec2(max(rect(dock.xz+vec2(.83,0),vec2(1.86,.13)),abs(p.y-4.05)-.125),5.));
 hit=nearer(hit,vec2(max(rect(dock.xz+vec2(2.4,0),vec2(.02,.02)),abs(p.y-3.4)-.59),5.));
 // Rows of navigation buoys, clipped to the plant perimeter.
 vec2 buoy=vec2(abs(p.x)-3.7,mod(p.z+2.,4.)-2.);
 float db=length(buoy);
 float limit=max(p.z-18.,-p.z-11.);
 hit=nearer(hit,vec2(max(max(db-.12,p.y-.65),limit),5.));
 hit=nearer(hit,vec2(max(max(db-.07,p.y-.97),limit),3.));
 return hit;
}
vec3 normal(vec3 p,float e){
 vec2 k=vec2(1.,-1.);
 return normalize(k.xyy*world(p+k.xyy*e).x+k.yyx*world(p+k.yyx*e).x+k.yxy*world(p+k.yxy*e).x+k.xxx*world(p+k.xxx*e).x);
}
vec3 mountains(vec3 d){
 vec3 skyCol=sky(d);
 float angle=atan(d.x,-d.z);
 for(int j=0;j<3;j++){
  float i=float(j);
  vec2 q=vec2(angle*8.+15.*i,3.*i+1.);
  float edge=(.055+.24*pow(abs(sin(angle*2.4+i*.7)),2.))*pow(fb(q)*1.65,2.)*(1.-i*.26);
  float valley=.35+.65*smoothstep(.035,.48,abs(angle));
  edge*=valley;
  if(d.y<edge){
    float rock=fb(q*vec2(10.,1.)+vec2(d.y*15.,d.y*8.));
    vec3 stone=mix(vec3(.07,.126,.161),vec3(.016,.044,.064),i*.47)*(.55+rock);
    stone+=vec3(.36,.22,.14)*smoothstep(.58,.8,rock)*smoothstep(.01,.14,edge);
    skyCol=mix(stone,vec3(1.,.60,.39),(.34-.125*i)*(.6+.55*max(0.,dot(d,sun)))+.10*exp(-d.y*26.));
  }
 }
 return skyCol;
}
// Trace toward the sun from each visible surface (including its reflection).
float visibility(vec3 origin){
 float t=.05,v=1.;
 for(int j=0;j<22;j++){
  float d=world(origin+t*sun).x;
  if(d<.006)return .08;
  v=min(v,9.*d/t);t+=max(.012,d*.86);if(t>24.)break;
 }
 return clamp(v,.08,1.);
}
vec3 ray(vec3 ro,vec3 rd,float last,bool mirror){
 float t=.035;vec2 h=vec2(1.);
 vec3 p;float glow=0.;
 for(int i=0;i<76;i++){
  p=ro+rd*t;h=world(p);
  float eps=max(.002,t*.00047);
  if(h.y==3.)glow+=exp(-abs(h.x)*7.)*.1;
  if(h.x<eps||t>last||t>66.||p.y>17.)break;
  t+=max(h.x*.87,.002);
  if(mirror&&i>=43)break;
 }
 if(!mirror)depth=min(last,t);
 vec3 teal=vec3(.03,.84,1.12);
 vec3 fog=vec3(.66,.43,.32)+.35*max(0.,dot(rd,sun));
 if(t>last||t>66.||h.x>max(.004,.00085*t))return (!mirror&&rd.y<0.)?vec3(-1.):mountains(rd)+glow*teal;
 vec3 n=normal(p,max(.004,t*.00041));
 float ndl=clamp(dot(n,sun),0.,1.);
 if(quality>=2&&ndl>0.)ndl*=visibility(p+n*.046);
 float ao=clamp(.36+world(p+n*.34).x*1.9,.25,1.);
 float rad=length(vec2(p.x,p.y-6.1));
 float a=atan(p.y-6.1,p.x);
 vec2 uv=h.y<5.5&&rad>6.4?vec2(a*8.,rad+p.z*.63):vec2(p.x+p.z,p.y);
 vec2 grid=uv*vec2(2.5,6.);
 float plate=hash(floor(grid));
 vec2 seam=abs(fract(grid)-.5);
 float cut=smoothstep(.43,.498,max(seam.x,seam.y));
 float edge=pow(1.-abs(dot(n,rd)),3.);
 vec3 alloy=mix(vec3(.038,.072,.09),vec3(.205,.258,.264),plate)*mix(1.,.42,cut);
 if(h.y==2.||h.y==5.)alloy=mix(alloy,vec3(.52,.54,.49),.43);
 if(h.y==4.)alloy=vec3(.04,.11,.13);
 if(h.y==6.&&fract(p.y*.71)<.10)alloy*=.28;
 if(h.y==2.&&mod(floor(a*7.639+.5),6.)<1.)alloy=vec3(.77,.2,.043)*(.5+plate);
 vec3 c=alloy*(vec3(.32,.58,.8)*(.53+.36*n.y)+vec3(2.2,1.14,.59)*ndl)*ao;
 c+=vec3(1.,.65,.42)*pow(max(0.,dot(reflect(rd,n),sun)),26.)*2.1;
 c+=vec3(.32,.45,.52)*edge*(.16+ndl)*ao;
 if(h.y==3.)c=teal*2.2;
 if(h.y==4.)c+=teal*.4;
 if(h.y==7.&&fract(p.y*2.)<.4)c+=vec3(2.,.16,.01);
 float lamp=step(.78,hash(floor(grid*vec2(1.65,1.))))*step(.62,fract(grid.y))*step(.22,fract(grid.x*1.65));
 c+=lamp*vec3(2.4,.85,.23)*step(.55,abs(n.z)+abs(n.x))*(h.y==2.?.35:1.);
 c+=teal*glow;
 return mix(c,fog,1.-exp(-t*(.002+.011*exp(-abs(p.y)*.9))));
}

float wave(vec2 p){
 p*=vec2(.94,2.2);
 return fb(p+vec2(tm*.25,-tm*.55))+.42*noise(p*5.+tm*.68)+.075*sin(5.*p.y+tm*.91);
}
vec3 ocean(vec3 p,vec3 rd,float t){
 float e=.009+.001*t;
 float base=wave(p.xz);
 vec3 n=normalize(vec3(base-wave(p.xz+vec2(e,0)),e*(25.+t*.7),base-wave(p.xz+vec2(0,e))));
 vec3 r=reflect(rd,n);r.y=abs(r.y);
 vec3 ref=vec3(0.);
 int rays=quality==3?3:1;
 for(int j=0;j<3;j++){
   if(j>=rays)break;
   float off=j==1?1.:(j==2?-1.:0.);
   vec3 rr=normalize(r+vec3(.008*off,off*.004,.002*off));
   if(quality==0)ref+=sky(rr);else ref+=ray(p+vec3(0,.015,0),rr,62.,true);
 }
 ref/=float(rays);
 if(quality>=2)ref*=.77+.23*visibility(p+vec3(0,.03,0));
 float fresnel=.12+.86*pow(1.-abs(dot(n,rd)),4.);
 vec3 c=mix(vec3(.007,.067,.09)*(.74+.6*base),ref,fresnel);
 float spec=max(0.,dot(r,sun));
 c+=vec3(1.,.48,.21)*(pow(spec,145.)*.53+pow(spec,1200.)*6.);
 float wake=abs(length(vec2(abs(p.x)-3.7,mod(p.z+2.,4.)-2.))-.24+.11*base);
 c+=vec3(.27,.63,.64)*exp(-wake*14.)*step(-10.,p.z)*step(p.z,18.);
 return mix(c,vec3(.5,.35,.29),smoothstep(24.,135.,t)*.8);
}
void main(){
 float shot=floor(phase);
 float k=fract(phase);tm=motion;
 vec3 ro,target;
 if(shot<1.){
  ro=vec3(-5.+k*7.,2.4+1.5*k,26.-k*8.);
  target=vec3(-1.7+k*2.,5.68,0.);
 }else if(shot<2.){
  ro=vec3(14.-k*11.,9.2-6.8*k,12.+sin(k*PI)*2.);
  target=vec3(1.,6.-k*1.8,0.);
 }else{
  ro=vec3(2.2-4.6*k,1.5+k*k*5.,14.-k*19.);
  target=vec3(-1.-4.*k,4.+k*2.,-3.-k*8.);
 }
 vec2 uv=(gl_FragCoord.xy-.5*size)/size.y;
 vec3 f=normalize(target-ro),x=normalize(cross(f,vec3(0,1,0))),y=cross(x,f);
 vec3 rd=normalize(f*(shot<1.?.986:.915)+uv.x*x+uv.y*y);
 float t=rd.y<0.?-ro.y/rd.y:1000.;
 vec3 col=ray(ro,rd,t,false);
 if(col.x<0.){depth=t;col=ocean(ro+rd*t,rd,t);}

 // Optical scatter, film response and a subtle lens fall-off.
 float streak=exp(-abs(rd.y-sun.y)*170.)*exp(-abs(rd.x-sun.x)*5.);
 col+=streak*vec3(.34,.11,.026);
 col*=vec3(.94,.96,1.06)*(1.04-.38*dot(uv,uv));
 col=(col*(2.51*col+.03))/(col*(2.43*col+.59)+.14);
 col=pow(max(col,0.),vec3(.49));
 col+=(hash(gl_FragCoord.xy)-.5)/216.;
 color=vec4(col,1.);
}
