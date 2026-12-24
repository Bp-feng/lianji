// Joint-based athlete, shoes and training equipment. No source images or network calls.
const {X,Y,Z,C,off,add,sub,mul,len,unit,at,mix,dot,cross,perpendicular,sin,cos,tilt,front,joint,loft,ell,ball,tube,rod,line,box}=require("./render.cjs")
const sides=[-1,1]
const side=(p,s,w)=>off(p,0,0,s*w)
function face(p,u,f){
  const z=unit(cross(f,u)), pt=(d,x,l=0)=>at(at(at(p,u,d),f,x),z,l)
  loft(p,u,f,[[-10,.3,.3,2],[-9,4,4,2],[-6,7,6.1,1],[-1,8.4,7.3],[5,8.6,7.5],[9,6.2,5.5],[11,.4,.4]],C.face)
  loft(p,u,f,[[2.6,8.6,7.55,-.15],[4,9.1,7.9],[8,7.65,6.9,-.35],[10,5.2,5,-.4],[11.3,.25,.25,-.6]],C.hair)
  ell(pt(3,-4.4),u,f,7.4,5.4,6.5,C.hair)
  ell(pt(-2.2,8.25),u,f,2.1,1.15,1,C.face,12)
  for(const s of sides)ell(pt(-1,-.1,s*7.1),u,f,2.1,1.3,1.25,C.skin,12)
}
function athlete(hip,angle=0,{vest=false,head=angle,bank=0,roll=false}={}){
  const axial=tilt(angle),F=front(angle)
  const U=roll?axial:add(mul(axial,cos(bank)),mul(Z,sin(bank)))
  const R=roll?Y:unit(cross(F,U))
  const forward=roll?unit(cross(U,R)):F
  const p=(a,b=0,c=0)=>at(at(at(hip,U,a),forward,b),R,c)
  const shoulder=s=>p(51,0,s*18.5), legRoot=s=>p(0,0,s*9.2)
  loft(hip,U,forward,[[3,10,14],[10,10.4,13.7],[17,9.3,13.3],[23,9.1,13.8],[34,10.4,16.3],[41,11,18.3,.6],[46,10.6,19.7,.3],[50,9.2,20.2],[53,8.1,19],[56,7,12.5],[59,5.2,6],[59,.1]],C.shirt)
  loft(hip,U,forward,[[-7,.4,.5],[-5,9.7,14,-1],[0,11.3,16.6,-1.4],[6,11.2,15,-.7],[10,10.5,13.9],[10,.1]],C.pants)
  loft(hip,U,forward,[[8,11.3,14.7,-.5],[11.5,10.7,14.1]],C.dark)
  loft(hip,U,forward,[[11.5,10.7,14.1],[12.35,10.6,14]],C.mark)
  for (const s of sides) {
    // Stretch panels on the side of the shirt.
    line([[15,13.05],[24,13.62],[36,16.85],[43,18.15]].map(([h,w])=>p(h,0,s*w)),.73,C.seam)
    ell(p(50,0,18.25*s),U,forward,7.4,8.15,7.5,C.shirt)
  }
  const hu=roll?U:tilt(head), hf=roll?forward:front(head)
  const hc=at(p(58),hu,12.8)
  tube(p(54),at(hc,hu,-5),5.55,C.skin,4.7)
  rod(p(57.7),U,1,6.85,C.dark)
  face(hc,hu,hf)
  if(vest) {
    loft(hip,U,forward,[[20,11.1,15.1],[35,12.7,18.5],[44,12.9,19.8],[49,11.3,18.2],[51,9.1,17.1]],C.dark)
    for(const s of sides){
      for(const a of [-1,1]){
        box(p(43,10*s,10*a),p(57,4*s,10*a),3.7,6.7,C.rack,forward)
        for(let i=0;i<2;i++){
          const z=(3.3+6.6*i)*a
          box(p(25,11*s,z),p(42,12*s,z),4,5.75,C.rack,forward)
          box(p(38,13*s,z),p(40,13*s,z),1,5.6,C.mark,forward)
        }
      }
      box(p(56,-4,10*s),p(56,4,10*s),3.4,6.6,C.rack,U)
    }
  }
  function arm(s,elbow,hand,{flat=false,grip=Z,dir=X,pivot=null}={}){
    const sh=shoulder(s), a=sub(elbow,sh),b=sub(pivot||hand,elbow)
    const l=len(a),k=len(b)
    loft(sh,a,forward,[[-3,4,4],[0,6.2,6.5],[l*.29,5.98,5.7],[l*.53,5.8,5.45,.6],[l*.71,5.1,4.6,.6],[l,.3+3.55,3.8]],C.skin)
    loft(sh,a,forward,[[-2,5.9,6.1],[l*.13,7.5,7.4],[l*.38,6.4,6.45],[l*.39,6.3,6.4],[l*.39,5.8]],C.shirt)
    loft(sh,a,forward,[[l*.356,6.61,6.64],[l*.39,6.49,6.5]],C.seam)
    ball(elbow,3.95,C.skin)
    loft(elbow,b,forward,[[0,3.8],[.19*k,4.85,4.3],[.32*k,4.5,4.1],[.54*k,3.72,3.5],[.81*k,2.5,2.8],[k,2.85,2.7]],C.skin)
    const wrist=pivot||mix(elbow,hand,.785), axis=unit(b)
    if(pivot)tube(pivot,hand,2.7,C.skin)
    rod(wrist,axis,1.65,3.23,C.dark)
    rod(at(wrist,axis,.8),axis,.55,3.31,C.mark)
    if(flat){
      ell(at(hand,dir,2),dir,Y,8.3,2.1,4,C.skin)
    }else{
      const normal=perpendicular(grip,axis)
      ell(hand,grip,normal,4.6,4.25,3.9,C.skin)
      for(let j=0;j<4;j++)ell(at(at(hand,grip,-2.85+1.9*j),normal,2.5),grip,normal,1.05,2.2,3.05,C.face,10)
      ball(at(at(hand,grip,2.85*s),normal,1.6),2.1,C.skin)
    }
  }
  function reach(s,hand,pole,opts){arm(s,joint(shoulder(s),hand,pole),hand,opts)}
  function leg(s,knee,ankle,foot=0,turn=0) {
    const top=legRoot(s),v=sub(knee,top), f=sub(ankle,knee)
    const length=len(v),l=len(f)
    const kneeDir=perpendicular(unit(f),forward)
    loft(top,v,R,[[0,7.7,9],[length*.42,8,9.9],[length*.62,7.3,8.8],[length*.78,6.5,7],[length*.97,5,5.45],[length,4.9]],C.skin)
    loft(top,v,R,[[-4,6.7,8.7],[1,8.82,11.65],[length*.23,9,11.3],[length*.48,8.59,10.3],[length*.51,8.66,10.4],[length*.51,7.6,9.62]],C.pants)
    loft(top,v,R,[[length*.45,8.73,10.58],[length*.495,8.74,10.57]],C.dark)
    const outside=perpendicular(unit(v),mul(R,s))
    line([at(mix(top,knee,.05),outside,8.65),at(mix(top,knee,.4),outside,8.72)],.94,C.mark)
    ell(knee,f,kneeDir,5.9,5.7,5.05,C.skin)
    loft(knee,f,kneeDir,[[0,4.95,4.75],[l*.16,5.3,5.3,-.4],[l*.33,6.4,5.62,-1.1],[l*.46,5.61,4.91,-1],[l*.7,3.6,3.55,-.5],[l*.91,3.05,3.1],[l,3.3,3.12]],C.skin)
    loft(knee,f,kneeDir,[[l*.77,3.84,3.65,-.4],[l*.89,3.52,3.4],[l*.99,3.45]],C.white)
    rod(mix(knee,ankle,.8),unit(f),.8,3.82,C.seam)
    shoe(ankle,foot,s*turn,roll?R:null,roll?forward:null)
  }
  function toFoot(s,ankle,foot=0,turn=0,pole=X) {
    leg(s,joint(legRoot(s),ankle,pole,44,43.5),ankle,foot,turn)
  }
  return {arm,reach,leg,toFoot,hip,shoulder,p,U,F:forward,R}
}
function shoe(a,r,yaw,up=null,f=null){
  const axis=up||tilt(-r)
  f=f||add(mul(front(-r),cos(yaw)),mul(Z,sin(yaw)))
  const p=(h,x)=>at(at(a,axis,h),f,x)
  loft(a,f,axis,[[-6,.2,.3,-1],[-5,4,4,-1],[0,5.63,4.65,-.6],[5,4.4,4.6,-1.3],[11,3.47,5.1,-2.31],[17,2.7,4.68,-2.8],[20,1,2.5,-3.6],[20.6,.15,.15,-4]],C.dark)
  loft(p(-6.12,0),f,axis,[[-6,.5,2],[-4,1.24,4.7],[5,1.18,4.78],[12,1.13,5.24],[18,1,4.65,.4],[20,.67,2.8,1],[21,.05,.05,1.5]],C.sole)
  for(let i=0;i<3;i++)rod(p(1.7-i*.78,6+i*2.15),unit(cross(f,axis)),2.68,.46,C.white)
}
function dumbbell(p,axis=Z,size=1){
  const u=unit(axis)
  rod(p,u,15*size,1.55,C.metal)
  for(const s of sides){
    const q=d=>at(p,u,s*d*size)
    tube(q(6.7),q(13.9),8.1*size,C.plate,8.1*size,12)
    tube(q(12.2),q(13.05),8.25*size,C.mark,8.25*size,12)
    tube(q(13.81),q(14.32),5.6*size,C.dark,5.6*size,12)
    tube(q(14.3),q(14.6),2.3*size,C.mark)
  }
}
function kettlebell(hand,s,rack){
  const base=off(hand,rack?-4:0,-11,s*(rack?9:5))
  ell(base,Y,X,9.3,8.8,8.8,C.plate)
  const l=off(hand,0,0,-6), r=off(hand,0,0,6)
  line([side(base,-1,5),l,r,side(base,1,5)],1.9,C.steel)
  rod(base,Z,8.6,3.3,C.mark)
}
function plate(p,axis,r,half=2.2){
  rod(p,axis,half,r,C.plate,32)
  rod(p,axis,half+.15,r*.88,C.rubber,32)
  rod(p,axis,half+.25,r*.78,C.rack,32)
  rod(p,axis,half+.45,r*.36,C.mark,28)
  rod(p,axis,half+.58,r*.25,C.dark)
}
function bar(p,wide=68,r=16){
  rod(p,Z,wide+11,1.53,C.metal)
  for(const s of sides){
    const q=side(p,s,wide)
    rod(q,Z,9,2.5,C.steel)
    plate(q,Z,r,3.5)
    rod(side(q,s,5),Z,1,3.6,C.mark)
  }
}
function rack(x,top,base=0,w=55,smith=false) {
  for(const s of sides){
    const a=[x,base+2,w*s],b=[x,top,w*s]
    box(off(a,-28),off(a,26),4,6,C.rack)
    if(smith){
      box(off(a,-11),off(b,-11),5,5,C.rack,X)
      tube(a,b,1.75,C.metal)
      box(off(b,-14),off(b,4),5,5,C.steel)
      rod(off(a,0,14),Y,3,3.6,C.mark)
    }else{
      box(a,b,5,5,C.rack,X)
      for(let h=top-8;h>top*.48;h-=9)rod([x,h,w*s],Z,2.65,.85,C.rubber)
      box(off(a,-3,top*.42),off(a,40,top*.42),3.7,4.8,C.steel)
    }
  }
}
function pad(a,b,thick=7,width=26,normal=Y){
  const u=unit(sub(b,a)),f=perpendicular(u,normal)
  box(a,b,thick,width,C.pad,f)
  box(at(a,f,-thick*.48),at(b,f,-thick*.48),1.25,width+.15,C.rack,f)
}
function bench(x=0,h=43,z=0,length=45,width=27) {
  const a=[x-length/2,h-4,z],b=[x+length/2,h-4,z]
  pad(a,b,8,width)
  for(const k of [.13,.87]){
    const p=mix(a,b,k),base=[p[0],2,z]
    box(p,base,5,5,C.rack,X)
    rod(base,Z,width*.64,2,C.steel)
  }
}
function post(x,z,h=164){
  box([x,1,z],[x,h,z],5,5,C.rack,X)
  box([x-15,2,z],[x+15,2,z],4,6,C.rack)
  box([x,2,z-12],[x,2,z+12],4,6,C.rack)
}
function pulley(p,end,high=false,r=.75){
  const [x,y,z]=p
  post(x,z,high?y+7:Math.max(y+5,64))
  rod(p,Z,3.1,5.5,C.steel)
  rod(p,Z,3.4,2.4,C.dark)
  line([p,end],r,C.mark)
  ball(end,1.8,C.mark)
}
function grip(hand,axis=Y){rod(hand,axis,7,1.52,C.metal)}
module.exports={athlete,sides,side,shoe,dumbbell,kettlebell,plate,bar,rack,pad,bench,post,pulley,grip}
