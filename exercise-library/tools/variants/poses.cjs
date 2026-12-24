// Pose library. Camera angles are measured from a side view towards the athlete's front.
const {begin,X,Y,Z,C,off,add,sub,mul,len,unit,at,mix,dot,cross,perpendicular,sin,cos,tilt,front,joint,loft,ell,ball,tube,rod,line,box}=require("./render.cjs")
const {athlete,sides,side,shoe,dumbbell,kettlebell,plate,bar,rack,pad,bench,post,pulley,grip}=require("./model.cjs")

const poses=new Map()
function pose(id,az,el,draw,detail=null,frames=[0,1]){
  if(poses.has(id))throw Error(id)
  poses.set(id,()=>frames.map(t=>{
    const f=begin(az,el)
    f.detail=detail
    draw(t,f)
    return f
  }))
}
function standing({hip=[0,94,0],angle=0,width=13,stride=0,vest=false,bank=0}={}){
  const b=athlete(hip,angle,{vest,bank})
  for(const s of sides)b.toFoot(s,[stride*s,7.3,width*s],0,6)
  return b
}
function seated(angle=0,chair=true,width=14) {
  const b=athlete([0,54,0],angle)
  if(chair)bench(-3,43,0,45,28)
  for(const s of sides)b.leg(s,[43,51,s*width],[48,7.3,(width+3)*s],0,6)
  return b
}
function kneeling(){
  const b=athlete([0,50,0])
  for(const s of sides)b.leg(s,[1,6,s*12],[-40,7,12*s],-176)
  return b
}
function freeHand(b,s=-1){
  const hand=b.p(9,8,s*17)
  b.reach(s,hand,[-.5,0,s])
}
function rest(b,s=-1){
  const h=b.p(-9,6,s*23)
  b.reach(s,h,[-1,0,s*.35])
}
function overhead(b,s,hand){
  b.reach(s,hand,[-1,0,s*.55])
}
function twoWeights(b,sep=26){
  for(const s of sides){
    const hand=off(b.shoulder(s),0,-61,s*(sep-18.5))
    b.reach(s,hand,[-1,0,0]); dumbbell(hand,X)
  }
}
function inclinePad(b,top=80,depth=-14){
  const d=depth<0?1:-1
  const p=(u,v)=>b.p(u,v)
  pad(p(3,depth),p(top,depth),7.8,29,b.F)
  const pt=p(top*.61,depth-4*d)
  box([pt[0],3,0],pt,5,6,C.rack,X)
  rod([pt[0],2.2,0],Z,22,2.2,C.steel)
  box([pt[0],2.4,0],[1,2.4,0],4,6,C.rack)
}
function lying(angle,floor=false){
  const b=athlete([0,floor?11.8:54,0],angle)
  if(!floor){
    bench(7,43,0,31)
    inclinePad(b)
  }
  for(const s of sides){
    if(angle< -90){
      b.leg(s,[39,72,s*10],[24,32,s*10],-22)
    }else if(floor){
      b.leg(s,[36,39,14*s],[69,7.4,17*s])
    }else b.leg(s,[42,47,s*19],[55,7.4,s*24],0,8)
  }
  if(angle< -90){
    box([5,41,0],[42,60,0],6,22,C.pad)
    box([39,36,0],[39,63,0],3,5,C.rack,X)
    rod([39,38,0],Z,18,6,C.pad)
    rod([29,72,0],Z,18,6,C.pad)
  }
  return b
}
// Chest. Dumbbell axes follow the grip. In the alternating press one side stays high.
function press(angle,mode){
  return t=>{
    const b=lying(angle,mode==="floor")
    for(const s of sides){
      const single=mode==="single"||mode==="floor"
      if(s===-1&&single){freeHand(b,s);continue}
      const high=mode==="alternate"?t!==s:!t
      const squeeze=mode==="squeeze", neutral=mode==="neutral"||squeeze
      const axis=neutral?X:Z
      let h,e
      if(high){
        h=off(b.shoulder(s),-4,61,s*((squeeze?8.3:neutral?14:21)-18.5))
        e=joint(b.shoulder(s),h,[.3,0,s])
      }else{
        const handZ=s*(squeeze?8.3:neutral?36:43)
        const height=mode==="floor"?-4:angle===-90?-8:-4
        e=off(b.shoulder(s),squeeze?28:neutral?23:16,height,s*(squeeze?3:neutral?19:25))
        h=[e[0]-(angle===-90?2:11),e[1]+(squeeze?28:31),handZ]
      }
      b.arm(s,e,h,{grip:axis});dumbbell(h,axis)
    }
  }
}
pose("neutral-dumbbell-press",16,25,press(-90,"neutral"))
pose("neutral-incline-dumbbell-press",23,11,press(-58,"neutral"))
pose("single-arm-dumbbell-press",12,21,press(-90,"single"))
pose("single-arm-floor-press",9,23,press(-90,"floor"))
pose("alternating-dumbbell-press",-39,27,press(-90,"alternate"),null,[1,0,-1])
pose("incline-squeeze-press",29,14,press(-56,"squeeze"))
function smithBench(angle,span){
  return t=>{
    const b=lying(angle)
    const x=b.p(51)[0]+(angle<-90?13:7)
    const p=[x,b.p(51)[1]+(t?15:61),0]
    rack(x,141,0,58,true)
    bar(p,68,12)
    for(const s of sides)b.reach(s,side(p,s,span),[1,-1,s*.45])
  }
}
pose("smith-decline-bench-press",-29,23,smithBench(-105,36))
pose("smith-close-grip-press",-37,25,smithBench(-90,19),"narrow")
pose("decline-dumbbell-fly",-33,31,t=>{
  const b=lying(-105)
  for(const s of sides){
    const hand=off(b.shoulder(s),5,t?60:11,s*(t?-8:58))
    b.reach(s,hand,[.8,-1,s],{grip:X});dumbbell(hand,X)
  }
})
pose("single-arm-chest-machine",35,12,t=>{
  const b=seated()
  inclinePad(b,68)
  for(const s of sides){
    const h=[s<0?22:t?61:21,102,s*32]
    const base=[-28,27,42*s]
    box([-28,3,42*s],[-28,91,42*s],5,6,C.rack,X)
    box([-28,3,42*s],[42,3,42*s],6,6,C.rack)
    box(base,side(h,s,10),4,5,C.rack)
    rod(base,Z,5,6,C.steel)
    rod(h,Z,13,1.8,s<0?C.seam:C.mark)
    if(s>0)b.reach(s,h,[0,-1,s])
    else b.reach(s,[25,66,-13],[-1,0,-.8])
  }
})
pose("single-arm-cable-press",18,11,t=>{
  const b=standing({stride:-22,angle:7,hip:[0,91,0]})
  const h=t?[69,139,15]:[22,138,33]
  freeHand(b)
  b.reach(1,h,[-1,-1,.7],{grip:Y})
  pulley([-82,137,42],h)
  grip(h)
})
function crossFly(reverse){
  return t=>{
    const out=reverse?t:!t,b=standing({width:17})
    const hand=out?[19,140,76]:[44,141,-23]
    b.reach(1,hand,[.1,-.8,1],{grip:Y})
    b.reach(-1,[-3,88,-26],[-1,0,-1])
    pulley([reverse?59:-20,143,reverse?-106:110],hand)
    grip(hand)
  }
}
pose("single-arm-cable-fly",68,22,crossFly(false))
pose("single-arm-rear-delt-fly",119,21,crossFly(true))
pose("weighted-dips",25,9,t=>{
  const b=athlete([0,t?95:129,0],t?22:14,{vest:true})
  for(const s of sides){
    const z=29*s, hand=[12,121,z]
    b.toFoot(s,[-46,b.hip[1]-65,10*s],-63,0)
    b.reach(s,hand,[-1,-.3,0],{grip:X})
    rod(hand,X,35,2.45,C.steel)
    rod(hand,X,13,2.8,C.dark)
    box([40,2,z],[40,121,z],5,5,C.rack,X)
    rod([17,2,z],X,43,2.2,C.rack)
  }
})
function prone(t,vest,forearms=false){
  const angle=forearms?84:t?90:72
  const hip=[0,19+86*cos(angle),0]
  const b=athlete(hip,angle,{vest,head:angle-7})
  for(const s of sides){
    const sh=b.shoulder(s)
    b.leg(s,[-42*sin(angle),hip[1]-43*cos(angle),s*10],[-86*sin(angle),19,s*11],-52)
    if(forearms){
      const e=[sh[0]+(vest?0:17),4.4,s*19]
      b.arm(s,e,off(e,30,-1.7),{flat:true})
    }else{
      const h=[47+(vest?0:s*9),2.6,s*28]
      b.reach(s,h,[-1,0,s*.53],{flat:true})
    }
  }
}
pose("weighted-push-up",13,13,t=>prone(t,true))
pose("staggered-push-up",29,38,t=>prone(t,false),"stagger")
pose("weighted-plank",12,12,()=>prone(0,true,true),null,[0])
pose("long-lever-plank",12,12,()=>prone(0,false,true),"lever",[0])

// Pull-ups, pulldowns and rows.
function pullUp(span,vest,assist=false){
  return t=>{
    const b=athlete([0,t?157:104,0],t?-6:0,{vest})
    rod([11,215,0],Z,66,2.2,C.metal)
    for(const s of sides){
      const k=off(b.hip,assist?21:8,assist?-39:-43,10*s)
      b.leg(s,k,off(k,-38,-20),-61)
      const h=[11,215,s*span]
      rod(h,Z,10,2.35,C.rubber)
      b.reach(s,h,[-.5,-1,s*.6])
      if(assist&&s===1){
        const q=off(k,-4,-6)
        line([[11,216,6],off(q,0,0,-6),q,off(q,0,0,6),[11,216,10]],1.45,C.band)
        rod([11,215,8],Z,3,3.4,C.band)
      }
    }
  }
}
pose("weighted-pull-up",57,7,pullUp(29,true),"over")
pose("weighted-chin-up",47,6,pullUp(19,true),"under")
pose("close-pull-up",62,10,pullUp(12,false),"narrow")
pose("band-assisted-pull-up",32,7,pullUp(26,false,true))
pose("neutral-lat-pulldown",35,12,t=>{
  const b=seated(-10), anchor=[17,191,0],h=[17,t?100:161,0]
  post(72,0,194)
  box(anchor,[72,191,0],5,6,C.rack)
  box([72,67,0],[32,67,0],4,6,C.rack)
  rod([32,67,0],Z,24,7,C.pad)
  rod(anchor,Z,3,6,C.steel)
  tube(anchor,off(h,0,7),.94,C.mark)
  rod(off(h,0,7),Z,21,1.8,C.steel)
  for(const s of sides){
    const hand=side(h,s,19)
    tube(off(hand,6,7),off(hand,6),1.6,C.metal)
    tube(off(hand,0,7),off(hand,6,7),1.6,C.metal)
    grip(hand,X)
    b.reach(s,hand,[-.6,-1,.4*s],{grip:X})
  }
},"parallel")
pose("half-kneeling-pulldown",70,10,t=>{
  const b=kneeling()
  for(const s of sides){
    const h=t?[14,102,s*27]:[11,152,s*52]
    pulley([14,182,s*91],h,true)
    grip(h,X)
    b.reach(s,h,[-.4,-1,s*.72],{grip:X})
  }
})
pose("single-arm-straight-pulldown",22,10,t=>{
  const b=standing({hip:[-16,91,0],angle:27})
  const h=t?[9,77,25]:[68,154,23]
  freeHand(b)
  b.reach(1,h,[-1,-1,.2])
  pulley([111,190,20],h,true)
  grip(h,Z)
})
function lowRow(wide){
  return t=>{
    const b=athlete([0,41,0],-4)
    bench(5,30,0,52)
    const p=[t?19:wide?54:58,wide?85:71,0]
    pulley([132,67,0],p)
    rod(p,Z,wide?47:26,1.7,C.metal)
    for(const s of sides){
      b.toFoot(s,[78,26,17*s],49)
      pad([79,11,s*17],[101,37,s*17],5,18,[-1,1,0])
      b.reach(s,side(p,s,wide?40:19),[-1,wide?-.2:-1,s*(wide?1.4:.22)])
    }
  }
}
pose("wide-cable-row",37,25,lowRow(true),"wide")
pose("underhand-cable-row",43,17,lowRow(false),"under")
function leverRow(high){
  return t=>{
    const b=seated(9)
    pad(b.p(24,15),b.p(54,15),8,30,[-1,0,0])
    box([30,2,0],[30,93,0],6,7,C.rack,X)
    const p=high?[89,53,37]:[48,14,39]
    const h=high?(t?[24,92,25]:[54,145,30]):(t?[15,79,24]:[68,93,25])
    box([p[0],2,p[2]],p,5,6,C.rack,X)
    box([-10,2,p[2]],[94,2,p[2]],4,6,C.rack)
    box(p,[h[0],h[1],p[2]],5,5,C.rack)
    rod(p,Z,5,7,C.steel)
    tube([h[0],h[1],p[2]],h,1.7,C.steel)
    rod(h,Y,9,1.9,C.mark)
    b.reach(1,h,[-1,-1,.23],{grip:Y})
    b.reach(-1,[38,65,-16],[-1,-1,-.4])
  }
}
pose("one-arm-machine-row",16,18,leverRow(false))
pose("one-arm-high-row",12,11,leverRow(true))
pose("dumbbell-bent-row",24,14,t=>{
  const b=standing({hip:[-21,85,0],angle:61})
  for(const s of sides){
    const h=t?b.p(21,19,24*s):off(b.shoulder(s),0,-62,s*7)
    b.reach(s,h,[-1,.35,s*.28],{grip:X})
    dumbbell(h,X)
  }
})
function deadlift(wide){
  return (t,f)=>{
    if(t===.5)f.detail="pause"
    const up=t===1,mid=t===.5
    const hip=up?[-2,94,0]:[-27,mid?67:wide?52:62,0]
    const b=standing({hip,angle:up?0:mid?61:wide?62:65})
    const hand=[13,up?(wide?94:85):mid?29:22,0]
    bar(hand,69,22)
    for(const s of sides)b.reach(s,side(hand,s,wide?51:25),[-1,0,s*.3])
  }
}
pose("paused-deadlift",24,7,deadlift(false),null,[0,.5,1])
pose("snatch-grip-deadlift",54,13,deadlift(true),"wide")
function hugPlate(b){
  const c=b.p(38,15)
  plate(c,b.F,16)
  for(const s of sides)b.reach(s,b.p(37,17,14*s),add(mul(b.U,-1),mul(b.R,s*.5)),{grip:b.U})
}
pose("weighted-back-extensions",26,15,t=>{
  const b=athlete([0,78,0],t?100:43)
  for(const s of sides)b.leg(s,[-30,46,11*s],[-60,15,12*s],-29)
  pad([-2,47,0],[13,65,0],10,40,[-1,1,0])
  box([-65,3,0],[5,55,0],7,7,C.rack)
  rod([-62,22,0],Z,23,6,C.pad)
  box([-69,3,0],[42,3,0],5,7,C.rack)
  box([5,3,0],[7,53,0],6,7,C.rack,X)
  hugPlate(b)
})

// Delts. The rear-delt row bends the elbows, the fly keeps an open arm arc.
function rearRaise(mode){
  return t=>{
    const row=mode==="row", sit=mode==="sit"
    const b=sit?seated(68):athlete([0,72,0],54)
    if(!sit){
      inclinePad(b,55,14)
      for(const s of sides)b.toFoot(s,[-55,11,s*18],-14)
    }
    for(const s of sides){
      const sh=b.shoulder(s),axis=row?Z:X
      const h=!t?off(sh,2,-61,9*s):row?off(sh,2,-30,s*33):off(sh,2,-7,s*61)
      const e=t&&row?off(sh,0,1,31*s):joint(sh,h,[-1,.35,s*.25])
      b.arm(s,e,h,{grip:axis})
      dumbbell(h,axis,.91)
    }
  }
}
pose("incline-rear-delt-fly",47,30,rearRaise("prone"))
pose("seated-rear-delt-fly",62,27,rearRaise("sit"))
pose("rear-delt-row",45,17,rearRaise("row"))
function lateral(mode){
  return t=>{
    const both=mode==="double",sit=mode==="sit",lean=mode==="lean",db=sit||mode==="single",behind=mode==="back"
    const b=sit?seated():lean?standing({hip:[0,92,18],bank:12,width:8}):standing()
    if(lean||mode==="single"){
      post(12,-44,159)
      b.reach(-1,[12,134,-44],[1,-1,-1],{grip:Y})
    }else if(!sit&&!both)freeHand(b)
    for(const s of sit||both?sides:[1]){
      const sh=b.shoulder(s)
      const h=t?off(sh,behind?-2:12,lean?-15:-4,s*59)
        :both?[23,89,-s*3]:off(sh,behind?-12:lean?21:5,lean?-55:-61,s*(lean?-19:9))
      b.reach(s,h,[-.6,.6,s],{grip:X})
      if(db)dumbbell(h,X,.91)
      else{
        const anchor=behind?[-28,11,-68]:lean?[12,11,-44]:[31,11,-s*88]
        if(lean){
          rod(anchor,Z,4,5.4,C.steel)
          tube(anchor,h,.9,C.mark)
        }else pulley(anchor,h)
        grip(h,X)
      }
    }
  }
}
pose("seated-lateral-raise",67,14,lateral("sit"))
pose("one-arm-lateral-raise",69,11,lateral("single"))
pose("lean-away-lateral-raise",70,12,lateral("lean"))
pose("behind-body-lateral-raise",-64,14,lateral("back"))
pose("double-cable-lateral-raise",76,10,lateral("double"))
pose("barbell-front-raise",32,13,t=>{
  const b=standing(),h=t?[61,145,0]:[18,86,0]
  bar(h,51,10)
  for(const s of sides)b.reach(s,side(h,s,21),[-1,-1,s*.5])
},"over")
function rackBell(b,s){
  const h=b.p(56,16,s*17)
  b.reach(s,h,[.55,-1,s*.36])
  kettlebell(h,s,true)
}
function shoulderPress(mode){
  return t=>{
    const kb=mode==="kb",neutral=mode==="neutral"
    const b=neutral?seated(-6):standing()
    if(neutral)inclinePad(b)
    if(kb)freeHand(b)
    for(const s of kb?[1]:sides){
      if(kb&&!t){rackBell(b,s);continue}
      const h=off(b.shoulder(s),t?2:neutral?24:7,t?62:9,s*(t?(neutral?-6:0):neutral?3:21))
      const axis=neutral?X:Z
      b.reach(s,h,[neutral?.9:.2,-1,s*(neutral?.3:1.6)],{grip:axis})
      if(kb)kettlebell(h,s,true)
      else dumbbell(h,axis)
    }
  }
}
pose("standing-db-shoulder-press",58,8,shoulderPress("db"))
pose("neutral-shoulder-press",43,11,shoulderPress("neutral"),"parallel")
pose("one-arm-kettlebell-press",51,9,shoulderPress("kb"))
function facePull(band){
  return t=>{
    const b=band?standing():kneeling()
    const anchor=[122,b.hip[1]+(band?70:79),0]
    const mid=[t?35:88,b.hip[1]+70,0]
    if(band){
      post(anchor[0],0,175)
      rod(anchor,Z,4,4,C.band)
    }else pulley(anchor,mid)
    for(const s of sides){
      const h=t?b.p(70,9,s*27):b.p(68,59,11*s)
      b.reach(s,h,[-1,-.38,s*1.6],{grip:X})
      tube(band?anchor:mid,h,1.3,band?C.band:C.steel)
      if(!band)ball(off(h,-4),3.3,C.rubber)
    }
  }
}
pose("kneeling-face-pulls",31,18,facePull(false))
pose("band-face-pulls",41,19,facePull(true))

// Elbow flexion and extension. Keep the elbow point fixed as the forearm rotates.
function pushdown(rope){
  return t=>{
    const b=standing({angle:6}),h=t?[17,84,0]:[37,121,0]
    const end=rope?off(h,14,t?24:29):h
    pulley([67,195,0],end,true)
    if(!rope)rod(h,Z,24,1.7,C.metal)
    for(const s of sides){
      const hand=side(h,s,rope?(t?24:10):17)
      if(rope){
        tube(end,hand,1.6,C.steel)
        ball(at(hand,unit(sub(hand,end)),4.7),3,C.dark)
      }
      b.arm(s,[6,114,21*s],hand,{grip:rope?Y:Z})
    }
  }
}
pose("reverse-cable-pushdown",28,9,pushdown(false),"under")
pose("rope-triceps-pushdown",47,13,pushdown(true),"parallel")
function overheadExtension(mode){
  return t=>{
    const cable=mode==="cable",band=mode==="band"
    const b=standing(cable||band?{stride:21,hip:[0,91,0],angle:cable?9:0}:{})
    if(!band)freeHand(b)
    for(const s of band?sides:[1]){
      const elbow=b.p(81,6,17*s)
      const h=t?b.p(112,6,s*17):b.p(63,-20,s*(band?9:13))
      const axis=mode==="db"?perpendicular(unit(sub(h,elbow)),X):Z
      b.arm(s,elbow,h,{grip:axis})
      if(cable){
        pulley([-76,10,19],h)
        grip(h,Z)
      }else if(band){
        line([[-10,1,-13+s*6],[-29,3,-13+s*6],[-13,130,17*s],h],1.3,C.band)
      }else dumbbell(h,axis,.88)
    }
  }
}
pose("single-arm-overhead-triceps-extension",-29,11,overheadExtension("db"))
pose("single-cable-overhead-triceps",-23,9,overheadExtension("cable"))
pose("band-overhead-triceps-extension",-41,9,overheadExtension("band"))
pose("incline-dumbbell-skull-crusher",-64,27,t=>{
  const b=lying(-55)
  for(const s of sides){
    const e=off(b.shoulder(s),-5,30,3*s)
    const h=t?off(e,-27,-16):off(e,-3,31)
    const axis=t?Y:X
    b.arm(s,e,h,{grip:axis})
    dumbbell(h,axis,.91)
  }
})
function curl(mode){
  return t=>{
    const preacher=mode==="preacher"||mode==="pHammer"
    const hammer=mode==="pHammer"||mode==="incline"
    const cable=mode==="preacher"||mode==="cable"
    const b=preacher?seated(10):hammer?seated(-34):standing()
    if(preacher){
      pad([14,96,0],[44,64,0],8,60,[1,1,0])
      box([32,2,0],[32,74,0],5,6,C.rack,X)
      rod([32,2,0],Z,25,2,C.steel)
    }else if(hammer)inclinePad(b)
    let middle
    for(const s of sides){
      const spacing=mode==="wide"?31:mode==="close"?12:hammer?25:mode==="db"?28:19
      const e=preacher?[33,85,s*22]:off(b.shoulder(s),hammer?1:4,-30,s*(hammer?7:3))
      const h=preacher?(t?[25,115,spacing*s]:[59,67,spacing*s])
        :off(e,t?18:hammer?5:12,t?25:-29,s*(spacing-Math.abs(e[2])))
      const axis=hammer?unit(cross(sub(e,h),Z)):Z
      b.arm(s,e,h,{grip:axis})
      if(hammer||mode==="db")dumbbell(h,axis,.92)
      middle=[h[0],h[1],0]
    }
    if(cable){
      rod(middle,Z,27,1.6,C.metal)
      pulley([preacher?118:79,10,0],middle)
    }else if(mode==="wide"||mode==="close")bar(middle,51,10)
  }
}
pose("cable-reverse-curl",27,11,curl("cable"),"over")
pose("cable-preacher-curl",19,12,curl("preacher"),"under")
pose("incline-hammer-curl",30,10,curl("incline"),"parallel")
pose("preacher-hammer-curl",26,17,curl("pHammer"),"parallel")
pose("dumbbell-reverse-curl",36,14,curl("db"),"over")
pose("wide-barbell-curl",62,10,curl("wide"),"underwide")
pose("close-barbell-curl",53,10,curl("close"),"undernarrow")
pose("cable-wrist-curl",20,21,t=>{
  const b=seated(36), h=[54,t?67:55,0]
  pulley([111,10,0],h)
  rod(h,Z,22,1.6,C.metal)
  for(const s of sides)b.arm(s,[25,64,s*17],side(h,s,14),{pivot:[49,61,s*14]})
},"under")

// Squats and split stances. Choose the hip offset from the bar path for the Smith rail.
function loadedBar(b,mode,rail=false){
  const frontSquat=mode==="front", low=mode==="low"
  const p=b.p(frontSquat?53:low?46:54,frontSquat?10:low?-12:-10)
  if(rail)rack(p[0],176,0,55,true)
  bar(p,66,15)
  for(const s of sides){
    const hand=side(p,s,frontSquat?23:low?45:39)
    if(frontSquat)b.reach(s,hand,[1,0,-s*.2])
    else b.reach(s,hand,[-.65,-1,s*.4])
  }
}
function squat(mode){
  return t=>{
    const heel=mode==="heel",low=mode==="low", smith=mode==="front"
    const angle=smith?(t?19:3):low?(t?49:18):heel?(t?30:14):(t?38:14)
    const x=smith?9-53*sin(angle)-10*cos(angle):t?(low?-25:heel?-14:-20):0
    const b=athlete([x,(t?47:94)+(heel?4:0),0],angle)
    for(const s of sides){
      b.toFoot(s,[0,heel?11.2:7.3,s*18],heel?-13:0,15,[1,0,.32*s])
      if(heel){
        box([-7,3,s*18],[14,.8,s*18],3,15,C.band)
        box([-7,1.3,s*18],[5,1.3,s*18],2.55,15,C.rubber)
      }
    }
    loadedBar(b,mode,smith)
  }
}
pose("high-bar-squat",-29,11,squat("high"),"high")
pose("low-bar-squat",-30,14,squat("low"),"low")
pose("heel-elevated-squat",30,10,squat("heel"))
pose("smith-front-squat",43,12,squat("front"))
function split(mode){
  return t=>{
    const rear=mode!=="db", smith=mode==="smith", angle=t?19:12
    const x=rear?10-54*sin(angle)+10*cos(angle):0
    const b=athlete([x,t?50:84,0],angle)
    b.toFoot(1,[34,7.3,12])
    if(rear){
      bench(-66,31,-12,28,44)
      b.toFoot(-1,[-56,49,-12],-111)
      if(!smith)rack(-28,161,0,55)
      loadedBar(b,"high",smith)
    }else{
      b.toFoot(-1,[-52,20,-12],-61)
      twoWeights(b,28)
    }
  }
}
pose("smith-bulgarian-split-squat",32,11,split("smith"))
pose("barbell-bulgarian-split-squat",39,14,split("bar"))
pose("dumbbell-split-squat",18,13,split("db"))
function walk(weights){
  return t=>{
    const x=35*t,b=athlete([x,t?51:94,0],t?10:2)
    for(const s of sides){
      if(!t)b.toFoot(s,s===1?[x+24,25,11]:[x,7.3,-11],s===1?-19:0)
      else if(s===t)b.toFoot(s,[x+36,7.3,11*s])
      else b.toFoot(s,[x-53,20,11*s],-62)
      if(!weights)freeHand(b,s)
    }
    if(weights)twoWeights(b,27)
  }
}
pose("walking-dumbbell-lunge",17,10,walk(true),null,[-1,0,1])
pose("walking-bodyweight-lunge",24,11,walk(false),null,[-1,0,1])

// Machine shin pads are on opposite sides for flexion and extension.
function roller(k,pt,s=1){
  const p=[k[0],k[1],s*32], q=[pt[0],pt[1],s*32]
  box(p,q,4.2,4.2,C.rack)
  rod(p,Z,4,5.3,C.steel)
  rod(p,Z,4.4,2.4,C.mark)
  rod(side(pt,s,6),Z,13,1.8,C.steel)
  rod(pt,Z,11,6.6,C.pad)
  rod(side(pt,s,9),Z,1,6.7,C.mark)
}
function kneeMachine(curl){
  return t=>{
    const b=athlete([0,65,0],-12)
    bench(5,54,0,55,43)
    inclinePad(b,68)
    b.leg(-1,[42,63,-15],[38,20,-18],-39)
    const k=[43,64,14], horizontal=curl?!t:t
    const a=off(k,horizontal?43:curl?-8:3,horizontal?-4:-43)
    b.leg(1,k,a,horizontal?75:0)
    const padCenter=off(mix(k,a,.81),horizontal?0:curl?-11:11,horizontal?(curl?-11:11):0)
    roller(k,padCenter)
    box([5,41,32],[43,64,32],5,5,C.rack)
    if(curl)rod([32,78,0],Z,25,6.1,C.pad)
    for(const s of sides){
      const h=[5,57,25*s]
      rod(h,X,14,2.2,C.steel)
      b.reach(s,h,[-1,0,s*.3],{grip:X})
    }
  }
}
pose("single-leg-extension",22,17,kneeMachine(false))
pose("single-seated-leg-curl",33,17,kneeMachine(true))
pose("single-lying-leg-curl",-21,21,t=>{
  bench(10,55,0,98,38)
  const b=athlete([0,66,0],94,{head:81})
  const k=[-44,62,13],a=t?[-39,105,13]:[-86,53,13]
  b.leg(1,k,a,t?1:-82)
  b.leg(-1,[-44,62,-13],[-86,53,-13],-82)
  roller(k,off(mix(k,a,.81),t?-11:-2,t?0:11))
  box([-22,42,32],[-44,62,32],5,5,C.rack)
  for(const s of sides){
    const h=[68,43,23*s]
    b.reach(s,h,[-1,-1,s*.5])
    tube([54,45,13*s],h,1.8,C.rack)
    grip(h,Z)
  }
})
function sled(mode){
  return t=>{
    const b=athlete([0,44,0],-47),up=tilt(45),along=tilt(-45)
    inclinePad(b,78)
    pad([-12,33,0],[24,41,0],8,39)
    const spacing=mode==="high"?17:mode==="wide"?28:11
    const pos=at(at(b.hip,up,t?56:85),along,mode==="high"?10:-5)
    const center=at(at(pos,up,11),along,mode==="high"?-10:5)
    pad(at(center,along,-30),at(center,along,34),6,84,mul(up,-1))
    for(let i=-25;i<=30;i+=5)rod(at(at(center,along,i),up,-3),Z,39,.63,C.steel)
    for(const s of sides){
      const h=[13,52,24*s]
      rod(h,X,12,2,C.steel)
      b.reach(s,h,[-1,-1,s*.4],{grip:X})
      b.toFoot(s,side(pos,s,spacing),45,mode==="wide"?15:4,[-1,1,s*(mode==="wide"?.49:.21)])
      const base=[12,4,s*33]
      box(base,at(base,up,129),5,5,C.rack)
      box(base,off(base,-63),4,5,C.rack)
      const foot=at(at(side(center,s,33),along,-27),up,5)
      const guide=at(base,up,dot(sub(foot,base),up))
      box(guide,foot,5,5,C.steel)
      rod(guide,up,10,4,C.metal)
      plate(side(foot,s,5),Z,12)
    }
  }
}
pose("high-foot-leg-press",-17,16,sled("high"),"feet-high")
pose("wide-leg-press",-31,23,sled("wide"),"feet-wide")
pose("narrow-leg-press",-26,20,sled("narrow"),"feet-narrow")

// Hip hinges, calves and hip isolation.
function hinge(mode){
  return t=>{
    const band=mode==="band", kick=mode==="kick"
    const b=athlete(t?[-26,band?84:89,0]:[0,94,0],t?(band?59:69):0)
    for(const s of sides){
      if(kick&&s===-1)b.toFoot(s,[-36,17,-16],-38)
      else b.toFoot(s,[0,7.3,s*13])
    }
    if(band){
      const top=b.p(51,-11)
      rod(top,Z,23,1.9,C.band)
      for(const s of sides){
        const h=side(top,s,23)
        b.reach(s,h,[-.5,-1,s*.6])
        line([h,[5,1,s*19],[5,1,s*7]],1.54,C.band)
      }
    }else if(kick)twoWeights(b,28)
    else{
      const h=[14,t?46:84,0]
      bar(h,66,16)
      for(const s of sides)b.reach(s,side(h,s,24),[-1,0,s*.3])
    }
  }
}
pose("stiff-legged-barbell-deadlift",26,11,hinge("bar"))
pose("kickstand-deadlift",30,18,hinge("kick"))
pose("band-good-morning",-32,11,hinge("band"))
pose("barbell-calf-raise",-15,7,t=>{
  const b=athlete([0,t?101:94,0],12)
  for(const s of sides)b.toFoot(s,[0,t?14.6:7.3,s*12],t?-26:0)
  rack(-36,169,0,55)
  loadedBar(b,"high")
})
pose("single-leg-seated-calf",17,10,t=>{
  bench(-3,43)
  const b=athlete([0,54,0],8)
  b.leg(-1,[42,51,-17],[45,7.3,-17])
  b.leg(1,[43,t?59:51,13],[44,t?15:7.3,13],t?-26:0)
  const h=[36,t?79:72,13]
  dumbbell(h,Y,.92)
  b.reach(1,h,[.9,-1,1],{grip:Y})
  b.reach(-1,[19,64,-18],[-1,-1,-1])
})
function cuff(a,p){
  const q=off(a,0,6)
  rod(q,Y,3.8,4.6,C.rubber)
  rod(q,Y,1.7,4.9,C.mark)
  pulley(p,q)
}
function hipSide(cable){
  return t=>{
    const b=athlete([0,94,-3],0)
    b.toFoot(-1,[0,7.3,-13])
    const ankle=cable?(t?[19,15,-26]:[7,22,55]):(t?[0,23,55]:[0,8,13])
    b.toFoot(1,ankle,0,3)
    const s=cable?1:-1,z=s*62
    post(15,z,150)
    b.reach(s,[15,131,z],[.2,-1,s],{grip:Y})
    freeHand(b,-s)
    if(cable)cuff(ankle,[15,13,91])
    else{
      const a=off(ankle,0,6),u=[0,13,-13]
      for(const k of sides)box(off(u,4*k),off(a,4*k),5,1,C.band)
      for(const q of [a,u])rod(q,Y,2.6,4.5,C.band)
    }
  }
}
pose("cable-hip-adduction",81,10,hipSide(true))
pose("band-hip-abduction",68,13,hipSide(false))

// The upper back stays on the bench (or floor), feet remain planted.
function bridge(mode){
  return t=>{
    const floor=mode==="floor",single=mode==="single"
    const angle=floor?(t?-116:-90):(t?-90:-57)
    const y=floor?12:52
    const hip=[-50-51*sin(angle),y-51*cos(angle),0]
    const b=athlete(hip,angle,{head:floor?-90:-56})
    if(!floor)bench(-53,41,0,29,66)
    b.toFoot(1,[45,7.3,13])
    if(single){
      const k=off(hip,16,41,-14)
      b.leg(-1,k,off(k,26,-34),8)
      for(const s of sides)b.reach(s,[-45,42,s*30],[-1,-1,s])
    }else{
      b.toFoot(-1,floor?[45,7.3,-15]:[65,8.5,-16],floor?0:26)
      const h=off(hip,2,floor?17:14)
      if(floor)dumbbell(h,Z)
      else{
        bar(h,65,16)
        rod(h,Z,20,5,C.pad)
      }
      for(const s of sides)b.reach(s,side(h,s,floor?11:29),[.25,-1,s*.5])
    }
  }
}
pose("single-leg-hip-thrust",-24,15,bridge("single"))
pose("kickstand-hip-thrust",-23,21,bridge("kick"))
pose("weighted-glute-bridge",17,14,bridge("floor"))
pose("band-clamshell",169,27,t=>{
  const b=athlete([0,17,0],-90,{roll:true})
  const k=[31,7,-31], upper=t?[38,40,-18]:[31,26,-31]
  b.leg(-1,k,[72,6,-17])
  b.leg(1,upper,[72,15,-17])
  const low=mix([0,8,0],k,.77),high=mix([0,26,0],upper,.77)
  for(const d of sides)box(off(low,0,-3,6*d),off(high,0,3,6*d),6,1.3,C.band,X)
  for(const q of [low,high])rod(q,[1,0,-1],3.2,7.35,C.band)
  b.arm(-1,[-80,5,-3],[-62,7,-28])
  freeHand(b,1)
})
pose("quadruped-cable-kickback",17,12,t=>{
  const b=athlete([0,50,0],78,{head:74})
  for(const s of sides)b.reach(s,[51,2.6,20*s],[-1,-1,s*.25],{flat:true})
  b.leg(-1,[0,6,-11],[-42,7,-11],-176)
  const ankle=t?[-81,53,15]:[-36,21,17]
  b.leg(1,t?[-43,64,15]:[6,7,17],ankle,t?-69:-91)
  const q=off(ankle,7,1)
  rod(q,X,3.9,4.6,C.rubber)
  rod(q,X,1.7,4.9,C.mark)
  pulley([111,10,32],q)
})
pose("weighted-crunch",19,12,t=>{
  const b=athlete([0,12,0],t?-64:-90,{head:t?-40:-81})
  for(const s of sides)b.toFoot(s,[65,7.3,s*16])
  hugPlate(b)
})
pose("kettlebell-front-rack-carry",34,11,t=>{
  const b=athlete([t*12,91,0])
  for(const s of sides){
    b.toFoot(s,[t*12+t*21*s,s===t?8:15,s*11],s===t?3:-25)
    rackBell(b,s)
  }
},null,[-1,1])

// The last eight variants have their own frames, including the two different bench stops.
// The last frame shows the stop. Cycling back to the first shows the return to lockout.
function benchStop(gap){
  return (t,f)=>{
    const b=lying(-90)
    const p=t===0?[-50,112,0]:t===.5?[-43,88,0]:[-40,67.1+gap,0]
    bar(p,70,11)
    for(const s of sides)b.reach(s,side(p,s,39),[.52,-1,s*.68])
    if(t===1)f.detail=gap?"hover":"touch"
  }
}
pose("paused-bench-press",-46,19,benchStop(0),null,[0,.5,1])
pose("spoto-press",-49,13,benchStop(2.5),null,[0,.5,1])
pose("jm-press",-38,27,t=>{
  const b=lying(-90)
  const p=t===0?[-48,116,0]:t===.5?[-46,94,0]:[-54,73,0]
  bar(p,68,9)
  for(const s of sides)b.reach(s,side(p,s,18),[1,0,s*.22])
},null,[0,.5,1])

pose("deficit-deadlift",34,9,t=>{
  const b=athlete(t?[-2,98.5,0]:[-27,61,0],t?0:66)
  box([-14,1.8,0],[32,1.8,0],3.6,49,C.rack)
  box([-14,4,0],[32,4,0],1,49,C.band)
  const p=[13,t?89:22,0]
  bar(p,70,22)
  for(const s of sides){
    b.toFoot(s,[0,11.8,s*13],0,6)
    b.reach(s,side(p,s,25),[-1,0,s*.2])
  }
},"platform")
pose("seated-barbell-press",52,10,t=>{
  const b=seated(-4)
  inclinePad(b,76)
  const p=t?[1,166,0]:[13,109,0]
  bar(p,64,14)
  for(const s of sides)b.reach(s,side(p,s,27),[.55,-1,s*.4])
})
pose("incline-y-raise",-31,18,t=>{
  const b=athlete([0,72,0],54)
  inclinePad(b,55,14)
  const base=b.p(7,18)
  box([base[0],3,0],base,5,6,C.rack,X)
  rod([base[0],2.2,0],Z,21,2.2,C.steel)
  for(const s of sides)tube(b.p(4,14,14.4*s),b.p(54,14,14.4*s),.72,C.mark)
  for(const s of sides){
    b.toFoot(s,[-55,11,s*18],-14)
    const h=t?b.p(102,0,55*s):off(b.shoulder(s),0,-62,s*7)
    const gripAxis=t?b.F:X
    b.reach(s,h,[-.6,.6,s],{grip:gripAxis})
    dumbbell(h,gripAxis,.73)
  }
})
pose("paused-squat",-38,12,(t,f)=>{
  const angle=t===0?14:t===.5?27:38
  const b=athlete([4-54*sin(angle)+10*cos(angle),94-47*t,0],angle)
  for(const s of sides)b.toFoot(s,[0,7.3,s*18],0,15,[1,0,.32*s])
  loadedBar(b,"high")
  if(t===1)f.detail="pause"
},null,[0,.5,1])
pose("barbell-rollout",23,16,t=>{
  // The knees and the two plates stay on the ground throughout the roll.
  const hip=at([0,6,0],tilt(t===0?-14:t===.5?36:73),44)
  const b=athlete(hip,t===0?53:t===.5?54:73)
  const sh=b.p(51),radius=18
  const p=[sh[0]+Math.sqrt(62.8**2-(sh[1]-radius)**2),radius,0]
  bar(p,61,radius)
  for(const s of sides){
    b.leg(s,[0,6,11*s],[-43,7,11*s],-176)
    b.reach(s,side(p,s,20),[-1,1,s*.22])
  }
},null,[0,.5,1])

module.exports={poses}
