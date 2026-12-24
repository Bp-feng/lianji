// Language-independent details for differences that are hard to see in a full-body view.
// Each inset is composed at render time. No labels are burned onto the athlete.
function diagram(name){
  if(!name)return null
  let art=""
  const mint="#43ead1", grey="#879db4", white="#dfe7ef", base="#121c28", dark="#33475c", ochre="#ffb751"
  function rect(x,y,w,h,fill,r=3,rot=0){
    art+=`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${fill}" transform="rotate(${rot} ${x+w/2} ${y+h/2})"/>`
  }
  function path(d,stroke,w=2,fill="none"){
    art+=`<path d="${d}" stroke="${stroke}" stroke-width="${w}" fill="${fill}" stroke-linejoin="round" stroke-linecap="round"/>`
  }
  function disc(x,y,r,fill){art+=`<circle cx="${x}" cy="${y}" r="${r}" fill="${fill}"/>`}
  function hand(x,y,s,palm,color=mint){
    art+=`<g transform="translate(${x} ${y}) scale(${s} 1)">`
    rect(-7,1,14,24,white,5)
    rect(-10,-8,20,24,color,5)
    for(let j=0;j<4;j++)rect(-10+j*5,-11,4.6,palm?13:7,color,2)
    if(palm){
      for(let j=0;j<4;j++)rect(-9+j*5,-8,3.8,11,white,2)
      rect(4,-3,7,17,grey,3,35)
    }else{
      rect(-13,0,6,12,mint,3,-23)
      rect(-9,8,18,4,dark)
    }
    art+="</g>"
  }
  if(name.startsWith("feet-")){
    rect(17,11,98,72,dark,7)
    for(let y=18;y<83;y+=7)rect(21,y,90,1.3,grey)
    const w=name==="feet-wide"?34:name==="feet-high"?20:11
    for(const s of [-1,1]){
      const x=66+w*s,y=name==="feet-high"?31:49
      art+=`<g transform="translate(${x} ${y}) rotate(${s*(w>24?16:4)})">`
      path("M-5 12 Q-4 4 -8 -5 Q-11 -18 0 -18 Q9 -18 8 -6 L5 12 Q0 19 -5 12",base,2,mint)
      path("M-5 -3 H5 M-4 2 H4",dark,2)
      art+="</g>"
    }
  }else if(name==="stagger"){
    for(const s of [-1,1]){
      const x=66+s*27,y=49+s*13
      rect(x-10,y-7,20,22,mint,5)
      rect(x-14*s-2,y-2,7,15,mint,3,s*37)
      for(let i=0;i<4;i++)rect(x-10+5.25*i,y-22+Math.abs(i-1)*2,4.2,19,mint,3)
    }
    path("M65 27 V67 M60 32 L65 27 L70 32 M60 62 L65 67 L70 62",grey,2)
  }else if(name==="lever"){
    path("M14 38 L56 31 L74 70 L112 70",white,10)
    path("M56 42 V70 H65",grey,2)
    path("M80 44 H111 M104 38 L111 44 L104 50",mint,4)
    disc(74,70,6,mint)
  }else if(name==="high"||name==="low"){
    path("M13 78 L16 46 Q19 39 48 32 L54 17 H78 L84 32 Q113 39 116 46 L119 78",grey,2,white)
    path("M24 49 Q66 71 108 49 M66 38 V76",grey)
    const y=name==="high"?34:51
    rect(5,y-4,122,8,dark)
    rect(12,y-2,108,4,mint)
    for(const x of [26,106])disc(x,y,5,mint)
  }else if(name==="touch"||name==="hover"){
    // Side-view close-up of the bar in relation to the chest.
    const gap=name==="hover",y=gap?26:44
    rect(9,77,114,6,grey)
    path("M28 75 Q48 59 65 61 Q91 61 113 69 L121 75 Z",white,2,white)
    disc(21,67,9,white)
    disc(65,y,17,grey)
    disc(65,y,14,dark)
    disc(65,y,6,mint)
    if(gap){
      path("M56 45 H81 M56 59 H81 M76 46 V58",ochre,2.6)
    }else{
      path("M57 60 H73",mint,3)
    }
    rect(96,14,7,21,mint,2)
    rect(108,14,7,21,mint,2)
  }else if(name==="platform"){
    path("M37 12 L60 12 L62 39 Q67 45 93 50 L99 55 L99 61 H28 L29 45 Z",white,2,white)
    rect(16,62,100,6,ochre,1)
    rect(16,68,100,11,grey,1)
    path("M9 80 H123",white)
    path("M64 44 L57 51 M73 47 L66 54 M82 50 L75 57",dark,3)
  }else if(name==="pause"){
    disc(66,46,29,dark);rect(53,31,9,30,mint);rect(70,31,9,30,mint)
    path("M17 76 H115",grey,3)
  }else{
    const w=name==="wide"?43:name==="narrow"?15:28
    const under=name==="under"||name==="underwide"||name==="undernarrow"
    const spacing=name==="underwide"?43:name==="undernarrow"?15:w
    if(name==="parallel"){
      for(const s of [-1,1]){
        const x=66+s*31
        rect(x-4,12,8,68,grey)
        rect(x-12,32,24,23,mint,5)
        for(let i=0;i<4;i++)rect(x-9,34+i*5,12,3,white,2)
      }
    }else{
      rect(5,32,122,8,grey,3)
      for(const s of [-1,1])hand(66+s*spacing,36,s,under)
      if(spacing!==28)path("M"+(66-spacing)+" 70 h"+(spacing*2)+" M"+(66-spacing)+" 66 v8 M"+(66+spacing)+" 66 v8",mint)
    }
  }
  return `<svg width="640" height="480" xmlns="http://www.w3.org/2000/svg"><g transform="translate(15 14)"><rect x="1" y="1" width="130" height="91" rx="14" fill="${base}" stroke="#435160" stroke-width="1.5"/>${art}</g></svg>`
}
module.exports={diagram}
