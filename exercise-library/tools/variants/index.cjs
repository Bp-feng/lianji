// Regenerate the variant frames in assets, or pass an output directory for a proof.
// Install sharp 0.34.3 first. All poses are computed locally from joint coordinates.
const fs=require("node:fs")
const path=require("node:path")
const {view,raster}=require("./render.cjs")
const {poses}=require("./poses.cjs")
const {diagram}=require("./insets.cjs")
const root=process.argv[2]||path.resolve(__dirname,"../../../app/src/main/assets/library/images")
const pick=process.argv.slice(3)
async function main(){
  const ids=pick.length?pick:[...poses.keys()]
  let count=0
  for(const id of ids){
    if(!poses.has(id))throw Error("No pose for "+id)
    const frames=poses.get(id)()
    const camera=view(frames)
    const dir=path.join(root,id)
    fs.mkdirSync(dir,{recursive:true})
    const names=frames.length===3?["start","mid","end"]:frames.length===2?["start","end"]:["hold"]
    for(let i=0;i<frames.length;i++){
      const buf=await raster(frames[i],camera,diagram(frames[i].detail))
      fs.writeFileSync(path.join(dir,names[i]+".webp"),buf)
      count++
    }
  }
  console.log(ids.length,"exercises,",count,"frames")
}
main().catch(e=>{ console.error(e); process.exitCode=1 })
