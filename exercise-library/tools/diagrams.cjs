// Original two-frame illustrations for activities without a matching CC0 pose.
// Optional: npm install --no-save sharp@0.34.3, then node tools/diagrams.cjs.
const sharp = require("sharp")
const fs = require("node:fs")
const path = require("node:path")
const root = path.resolve(__dirname, "../../app/src/main/assets/library/images")
const ink = "#090b10", steel = "#415167", dim = "#8394ab", white = "#e3e9ee", mint = "#50dbca"
let art
function line(points, width, color) {
  art += `<polyline points="${points.join(" ")}" fill="none" stroke="${color}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round"/>`
}
function dot([x,y],r,fill,stroke="none",w=0) {
  art += `<circle cx="${x}" cy="${y}" r="${r}" fill="${fill}" stroke="${stroke}" stroke-width="${w}"/>`
}
function step([x,y],[a,b],n) { return [x+(a-x)*n,y+(b-y)*n] }
function limb(a,b,r,s,color) {
  const d = Math.atan2(b[1]-a[1],b[0]-a[0])
  const p = ([x,y],z) => [x-Math.sin(d)*z,y+Math.cos(d)*z]
  art += `<polygon points="${[p(a,r),p(b,s),p(b,-s),p(a,-r)].join(" ")}" fill="${color}"/>`
  dot(a,r,color)
  dot(b,s,color)
}
function arm(a,[b,c],back=false,accent=false) {
  const color=back?dim:white
  limb(a,b,8,5,accent?mint:color)
  limb(b,c,5.5,3.8,color)
  dot(c,5.6,color)
}
function leg(a,[b,c,d],back=false,accent=false) {
  const color=back?dim:white
  limb(a,b,13,6,color)
  limb(a,step(a,b,.65),14,11,back?steel:accent?mint:"#586e8f")
  limb(b,c,6,4,color)
  limb(step(b,c,.25),c,7,3.7,color)
  limb(c,d,5,4,back?steel:"#bdcedb")
}
function trunk(hip,shoulder,head) {
  line([shoulder,head],12,dim)
  limb(hip,shoulder,13,18,"url(#shirt)")
  limb(hip,step(hip,shoulder,.14),15,14,steel)
  dot(head,13,white)
  line([step(head,shoulder,.05),step(head,shoulder,.2)],10,white)
}
function figure([hip,shoulder,head],legs,arms,mode="") {
  leg(hip,legs[0],true)
  arm(shoulder,arms[0],true)
  trunk(hip,shoulder,head)
  leg(hip,legs[1],false,mode==="legs")
  arm(shoulder,arms[1],false,mode==="arms")
}
function cable(x,y,end){
  line([[x,36],[x,276]],7,steel)
  line([[x-18,278],[x+18,278]],6,dim)
  line([[x,y],end],2,mint)
  dot([x,y],7,steel,dim,3)
  dot(end,7,ink,mint,2)
}
function gym(id,t){
  if(id==="cable-rear-delt-fly"){
    for (const k of [-1,1]) {
      const p=(x,y)=>[160+k*x,y]
      const hand=t?p(121,98):p(13,123)
      cable(160-k*138,99,hand)
      leg(p(10,169),[p(19,220),p(24,271),p(38,276)],k<0)
      arm(p(24,99),[p(t?73:34,t?101:114),hand],false,true)
    }
    trunk([160,169],[160,99],[160,65])
    line([[138,99],[182,99]],20,"#c4d2e0")
    line([[137,98],[147,100]],14,mint)
    line([[183,98],[173,100]],14,mint)
  } else if(id==="single-arm-cable-lat-pulldown"){
    const hand=t?[191,143]:[196,70]
    cable(247,35,hand)
    figure([[146,219],[143,151],[149,118]],
      [[[199,217],[203,272],[221,276]],[[136,272],[82,271],[77,256]]],
      [[[176,179],[196,210]],[t?[157,191]:[169,112],hand]],"arms")
  } else {
    const bay=id==="bayesian-curl"
    const hand=bay?(t?[168,115]:[121,190]):(t?[179,199]:[217,139])
    cable(bay?55:244,bay?265:38,hand)
    figure([[152,168],[159,102],[164,69]],
      [[[135,220],[114,270],[132,275]],[[179,215],[184,270],[204,275]]],
      [[[169,146],[190,179]],[bay?[130,145]:[166,151],hand]],"arms")
  }
}
function sled(id,t){
  const push=id==="sled-push"
  const x=push?240+t*12:254-t*14
  line([[x-43,275],[x+40,275]],7,dim)
  line([[x,270],[x,214]],7,steel)
  for(let j=0;j<4;j++) line([[x-24,263-8*j],[x+24,263-8*j]],7,j%2?steel:dim)
  if(push){
    line([[x-34,272],[x-34,148]],6,dim)
    const hip=[98+t*12,204]
    const legs=[[[94,243],[62,265],[77,274]],[[56,237],[21,263],[32,275]]]
    if(t) legs.reverse()
    figure([hip,[146+t*12,162],[166+t*12,136]],legs,
      [[[174+t*12,166],[x-34,172]],[[174+t*12,177],[x-34,186]]],"legs")
  }else{
    line([[142,166],[x-39,268]],3,mint)
    const legs=[[[111,214],[100,269],[119,275]],[[81,221],[48,269],[67,275]]]
    if(t) legs.reverse()
    figure([[81,175],[67,112],[72,79]],legs,
      [[[107,136],[142,166]],[[104,142],[142,166]]],"legs")
  }
}
function outdoor(id,t){
  const run=id==="outdoor-run",hike=id==="hiking"
  for(let i=0;i<3;i++) line([[0,230+i*9],[75,170+i*9],[146,230+i*9],[250,146+i*9],[320,214+i*9]],2,"#1b2431")
  const legs=run?[[[206,191],[225,241],[241,245]],[[129,216],[80,208],[77,223]]]:
    [[[190,217],[204,270],[222,275]],[[135,220],[103,263],[118,275]]]
  const arms=run?[[[136,131],[96,110]],[[193,138],[229,109]]]:
    [[[132,141],[105,174]],[[182,143],[217,151]]]
  if(t) {legs.reverse();arms.reverse()}
  figure([[157,169],[run?171:161,104],[run?182:168,72]],legs,arms,"legs")
  if(hike){
    limb([129,106],[124,150],16,15,"#5da797")
    line([[121,121],[136,123]],3,ink)
    line([[145,103],[160,101],[151,140]],4,mint)
    line([[218,143],[211,277]],3,dim)
  }
}
function bike(t){
  const crank=[157,229],top=[125,156],front=[220,163]
  for(const x of [73,247]){
    dot([x,222],52,"none",dim,5)
    dot([x,222],5,dim)
  }
  line([[73,222],top,crank,[73,222]],5,mint)
  line([crank,front,top],5,mint)
  line([[247,222],[213,139],[233,135]],5,dim)
  line([[102,153],[139,153]],6,dim)
  line([[145,248],[169,210]],4,dim)
  const legs=[[[178,176],[157,205],[175,211]],[[157,201],[132,240],[149,249]]]
  if(t) legs.reverse()
  figure([[126,139],[180,99],[207,83]],legs,
    [[[200,130],[233,135]],[[204,131],[230,137]]],"legs")
  line([[195,74],[209,68],[222,74]],10,mint)
}
function swim(id,t){
  const breast=id==="breaststroke-swim"
  let legs=[[[104,154],[55,147],[36,144]],[[106,166],[58,181],[39,182]]]
  let arms=[[[253,152],[295,149]],[[206,192],[162,197]]]
  if(id==="lap-swimming"){
    // Pushing off the wall, then strokes, seen from above.
    if(t){
      legs=[[[104,151],[57,146],[38,143]],[[104,169],[57,174],[38,177]]]
      arms=[[[256,137],[299,145]],[[190,208],[145,194]]]
    } else{
      legs=[[[106,154],[62,154],[33,152]],[[106,166],[62,166],[33,168]]]
      arms=[[[254,147],[298,156]],[[254,173],[298,164]]]
    }
  }else if(breast){
    if(t){
      legs=[[[111,124],[151,92],[158,79]],[[111,196],[151,228],[158,241]]]
      arms=[[[213,105],[243,141]],[[213,215],[243,179]]]
    } else{
      legs=[[[106,154],[55,154],[37,155]],[[106,166],[55,166],[37,165]]]
      arms=[[[254,147],[298,156]],[[254,173],[298,164]]]
    }
  }else if(t){
    legs.reverse()
    arms=[[[193,201],[151,193]],[[193,111],[240,102]]]
  }
  if(id==="freestyle-swim"){
    line([[8,148],[312,148]],2,"#3d888c")
    figure([[149,159],[213,152],[242,144]],legs,arms,"arms")
  }else{
    leg([149,154],legs[0],true)
    leg([149,166],legs[1])
    trunk([149,160],[207,160],[227,160])
    arm([207,144],arms[0],false,true)
    arm([207,176],arms[1],false,true)
  }
  for(const y of [65,253]) for(let i=0;i<5;i++) line([[i*66,y],[i*66+44,y]],3,i%2?steel:"#3d888c")
  if(id==="lap-swimming"&&!t){
    line([[17,40],[17,280]],14,steel)
    for(let y=52;y<280;y+=24) line([[13,y],[21,y]],2,ink)
  }
}
async function render(id,fn,t){
  art = '<svg xmlns="http://www.w3.org/2000/svg" width="640" height="640" viewBox="0 0 320 320"><defs><linearGradient id="shirt" x2="1" y2="0.5"><stop stop-color="#98aec4"/><stop offset="1" stop-color="#e0e9f1"/></linearGradient></defs><rect width="320" height="320" fill="#090b10"/>'
  if(fn!==swim) line([[12,281],[308,281]],2,"#293446")
  fn(id,t)
  const dir=path.join(root,id)
  fs.mkdirSync(dir,{recursive:true})
  await sharp(Buffer.from(art+"</svg>")).webp({quality:89}).toFile(path.join(dir,t?"end.webp":"start.webp"))
}
async function main(){
  for(const [fn,ids] of [
    [gym,["single-arm-cable-lat-pulldown","single-arm-cable-pushdown","bayesian-curl","cable-rear-delt-fly"]],
    [outdoor,["outdoor-run","brisk-walk","hiking"]],
    [sled,["sled-push","sled-drag"]],
    [swim,["lap-swimming","freestyle-swim","breaststroke-swim"]],
    [(_,t)=>bike(t),["outdoor-cycling"]]
  ]) for(const id of ids) for(const t of [0,1]) await render(id,fn,t)
}
main().catch(e=>{ console.error(e);process.exitCode=1 })
