// Tiny offline orthographic renderer. Units are centimetres, +Y is up, +X faces forward.
// An exercise shares one camera and one scale over all phases of the movement.
const sharp = require("sharp")
const X=[1,0,0], Y=[0,1,0], Z=[0,0,1]
const add=(a,b)=>[a[0]+b[0],a[1]+b[1],a[2]+b[2]]
const off=(a,x=0,y=0,z=0)=>[a[0]+x,a[1]+y,a[2]+z]
const sub=(a,b)=>[a[0]-b[0],a[1]-b[1],a[2]-b[2]]
const mul=(a,k)=>[a[0]*k,a[1]*k,a[2]*k]
const dot=(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2]
const cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]]
const len=v=>Math.sqrt(dot(v,v))
const unit=v=>mul(v,1/(len(v)||1))
const at=(a,u,d)=>add(a,mul(u,d))
const mix=(a,b,t)=>at(a,sub(b,a),t)
const rad=d=>d*Math.PI/180
const cos=d=>Math.cos(rad(d)), sin=d=>Math.sin(rad(d))
const tilt=a=>[sin(a),cos(a),0]
const front=a=>[cos(a),-sin(a),0]
const clamp=(v,min,max)=>Math.min(max,Math.max(min,v))
function project(v,u) {return sub(v,mul(u,dot(v,u)))}
function perpendicular(u,hint) {
  let p=project(hint,u)
  if (len(p)<.001) p=project(Math.abs(u[1])<.9?Y:Z,u)
  return unit(p)
}
// Two-bone inverse kinematics. The pole picks the correct side for the joint.
function joint(a,b,pole,l=31,k=32) {
  const d=sub(b,a), u=unit(d), s=clamp(len(d),Math.abs(l-k)+.01,l+k-.02)
  const r=(l*l-k*k+s*s)/(2*s)
  return at(at(a,u,r),perpendicular(u,pole),Math.sqrt(Math.max(0,l*l-r*r)))
}
const C={
  skin:0xc2cddb, face:0xcdd6dd, shirt:0xe9eff5, hair:0x273446, seam:0x899cb0,
  dark:0x222e43, pants:0x344765, pad:0x314566, plate:0x33455a, steel:0x768ba5,
  rack:0x495e76, metal:0xb4c3d6, rubber:0x1b2533, mark:0x32e5d0, band:0xffae54,
  white:0xe6eef5,sole:0x94a9c1,
}
const normals=20
let scene
function begin(angle,elevation=11) {
  scene={meshes:[],angle,elevation,detail:null,ground:0}
  return scene
}
// Smooth rings. Each row gives distance along the axis, front and lateral radii,
// then the two optional offsets of that cross section.
function loft(a,axis,orientation,profile,color,n=normals) {
  const u=unit(axis), f=perpendicular(u,orientation), r=cross(f,u)
  const rings=profile.map(([d,w,h=w,dx=0,dz=0])=>{
    const center=at(at(at(a,u,d),f,dx),r,dz)
    return Array.from({length:n},(_,i)=>at(at(center,f,w*cos(i*360/n)),r,h*sin(i*360/n)))
  })
  const vertex=rings.map((row,j)=>row.map((p,i)=>{
    const l=row[(i+n-1)%n], h=row[(i+1)%n]
    const below=rings[Math.max(0,j-1)][i], above=rings[Math.min(j+1,rings.length-1)][i]
    return [p,unit(cross(sub(above,below),sub(h,l)))]
  }))
  scene.meshes.push({vertex,color})
}
function ell(center,up,forward,h,d,w,color,n=normals) {
  const rows=[]
  for(let i=0;i<=10;i++) {
    const k=sin(i*18),k1=Math.max(.001,k)
    rows.push([-cos(i*18)*h,d*k1,w*k1])
  }
  loft(center,up,forward,rows,color,n)
}
function ball(center,size,col) { ell(center,Y,X,size,size,size,col,14) }
function tube(a,b,r,col,r2=r,n=16) {
  const l=len(sub(a,b))
  if (l<.01) return
  const lip=Math.min(r*.14,l*.18)
  loft(a,sub(b,a),X,[[0,.002],[0,r*.91],[lip,r],[l-lip,r2],[l,r2*.91],[l,.002]],col,n)
}
function rod(p,u,half,r,col,n=16){tube(at(p,u,-half),at(p,u,half),r,col,r,n)}
function line(points,r,col){
  points.forEach((v,i)=>{if(i)tube(points[i-1],v,r,col,r,10);if(i>0&&i<points.length-1)ball(v,r,col)})
}
function box(a,b,depth,width,col,orient=Y){
  const u=unit(sub(b,a)),d=perpendicular(u,orient),w=cross(d,u)
  const p=(end,i,j)=>at(at(end,d,depth*i*.5),w,width*j*.5)
  for(const [a0,b0,side] of [[a,b,d],[a,b,w]]) {
    for(const k of [-1,1]){
      const n=mul(side,k), v=(end,i)=>[side===d?p(end,k,i):p(end,i,k),n]
      scene.meshes.push({vertex:[[v(a0,-1),v(a0,1)],[v(b0,-1),v(b0,1)]],color:col})
    }
  }
  for(const end of [a,b]){
    const n=mul(u,end===a?-1:1),v=(i,j)=>[p(end,i,j),n]
    scene.meshes.push({vertex:[[v(-1,-1),v(-1,1)],[v(1,-1),v(1,1)]],color:col})
  }
}
function axes(angle,el) {
  const eye=[sin(angle)*cos(el),sin(el),cos(angle)*cos(el)]
  const right=[cos(angle),0,-sin(angle)],up=cross(eye,right)
  return [right,up,eye]
}
function view(scenes){
  const {angle,elevation}=scenes[0]
  const [right,up,eye]=axes(angle,elevation)
  let x0=1e6,x1=-1e6,y0=1e6,y1=-1e6
  for(const frame of scenes)for(const {vertex} of frame.meshes)for(const row of vertex)for(const [p] of row) {
    const x=dot(p,right), y=dot(p,up)
    x0=Math.min(x,x0);x1=Math.max(x,x1);y0=Math.min(y,y0);y1=Math.max(y,y1)
  }
  if(!Number.isFinite(y1+x1))throw Error("Non-finite pose coordinates")
  const scale=Math.min(581/(x1-x0),423/(y1-y0))
  return {right,up,eye,scale,cx:320-(x1+x0)*scale/2,cy:233+(y1+y0)*scale/2,
    floor:233+(y1-y0)*scale/2}
}
function triangle(buf,zbuf,width,height,a,b,c,hue){
  const dx=b[0]-a[0],dy=b[1]-a[1],ex=c[0]-a[0],ey=c[1]-a[1]
  const k=dx*ey-dy*ex
  if(Math.abs(k)<.00001)return
  const xl=Math.max(0,Math.ceil(Math.min(a[0],b[0],c[0])))
  const xr=Math.min(width-1,Math.floor(Math.max(a[0],b[0],c[0])))
  const yl=Math.max(0,Math.ceil(Math.min(a[1],b[1],c[1])))
  const yr=Math.min(height-1,Math.floor(Math.max(a[1],b[1],c[1])))
  const ux=ey/k,uy=-ex/k,vx=-dy/k,vy=dx/k
  for(let y=yl;y<=yr;y++){
    let i=y*width+xl
    let u=ux*(xl-a[0])+uy*(y-a[1]),v=vx*(xl-a[0])+vy*(y-a[1])
    for(let x=xl;x<=xr;x++,i++,u+=ux,v+=vx){
      if(u<-.00001||v<-.00001||u+v>1.00001)continue
      const w=1-u-v,z=a[2]*w+b[2]*u+c[2]*v
      if(z<=zbuf[i])continue
      zbuf[i]=z
      const light=a[3]*w+b[3]*u+c[3]*v
      const gloss=a[4]*w+b[4]*u+c[4]*v
      buf[i*3]=light*(hue>>>16)+gloss*.88
      buf[i*3+1]=light*((hue>>8)&255)+gloss
      buf[i*3+2]=light*(hue&255)+gloss*1.17
    }
  }
}
async function raster(frame,camera,overlay,ss=2){
  const {right,up,eye,cx,cy,scale,floor}=camera
  const width=640*ss,height=480*ss
  const buf=new Uint8ClampedArray(width*height*3)
  const depth=new Float32Array(width*height).fill(-1e5)
  const key=unit(add(add(mul(right,-.53),mul(up,.82)),mul(eye,.65)))
  const edge=unit(add(add(mul(right,.95),mul(up,.4)),mul(eye,-.35)))
  const half=unit(add(key,eye))
  for(const {vertex,color} of frame.meshes){
    const metal=color===C.metal||color===C.steel||color===C.plate
    let prev=null
    for(const row of vertex){
      const xy=row.map(([p,n])=>{
        const rim=Math.max(0,1-Math.abs(dot(n,eye)))**3
        const base=(color===C.mark||color===C.band ? .71 : .50)
        const light=base+.57*Math.max(0,dot(n,key))+.16*Math.max(0,dot(n,edge))+.08*dot(n,up)
        const shine=(metal?65:14)*Math.max(0,dot(n,half))**(metal?21:10)
        const gloss=shine+rim*(12+41*Math.max(0,dot(n,edge)))
        return [(cx+dot(p,right)*scale)*ss,(cy-dot(p,up)*scale)*ss,dot(p,eye),light,gloss]
      })
      if(prev){
        const n=xy.length,limit=n===2?1:n
        for(let i=0;i<limit;i++){
          const j=(i+1)%n
          triangle(buf,depth,width,height,prev[i],prev[j],xy[i],color)
          triangle(buf,depth,width,height,prev[j],xy[j],xy[i],color)
        }
      }
      prev=xy
    }
  }
  // Contact shadows at overlaps, subtle fill behind the silhouette.
  const taps=[1.6,4.2,9].flatMap(d=>Array.from({length:8},(_,i)=>{
    const a=45*i+d*4
    return [Math.round(scale*ss*d*cos(a))+Math.round(scale*ss*d*sin(a))*width,d]
  }))
  for(let i=0;i<depth.length;i++){
    const z=depth[i],o=i*3
    if(z< -1e4){
      const x=(i%width/ss-320)/307,y=Math.floor(i/width)/ss
      const bg=Math.max(0,1-x*x-((y-235)/245)**2)
      const shadow=frame.ground===false?0:Math.max(0,1-((y-floor+4)/26)**2-x*x*1.3)
      buf[o]=12+5*bg+3*shadow;buf[o+1]=12+8*bg+6*shadow;buf[o+2]=13+12*bg+11*shadow
      continue
    }
    let occlusion=0
    for(let j=0;j<taps.length;j++){
      const delta=depth[i+taps[j][0]]-z
      if(delta>taps[j][1]*.82&&delta<21)occlusion+=1-delta/24
    }
    const ao=Math.max(.62,1-.028*occlusion)
    buf[o]*=ao;buf[o+1]*=ao;buf[o+2]*=ao
  }
  let im=sharp(Buffer.from(buf.buffer),{raw:{width,height,channels:3}})
  if(ss!==1) im=im.resize(640,480)
  if(overlay)im=im.composite([{input:Buffer.from(overlay)}])
  return im.webp({quality:89,effort:4}).toBuffer()
}
module.exports={begin,view,raster,X,Y,Z,C,off,add,sub,mul,len,unit,at,mix,dot,cross,perpendicular,clamp,sin,cos,tilt,front,joint,loft,ell,ball,tube,rod,line,box}
