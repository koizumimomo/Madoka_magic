// Original PixelFX photograph atlas and editable, low-cube-count GeckoLib gallery props.
// Usage: node tools/render-atonement-gallery.mjs <PixelFX checkout> [preview.png]
import {mkdirSync,writeFileSync} from 'node:fs';
import {dirname,resolve,join} from 'node:path';
import {fileURLToPath,pathToFileURL} from 'node:url';
const root=resolve(dirname(fileURLToPath(import.meta.url)),'../..');
const upstream=resolve(process.argv[2]);
const load=p=>import(pathToFileURL(join(upstream,p)).href);
const {createFrame,painterFor,composite,hex}=await load('src/core/index.js');
const {encodePNG}=await load('tools/lib/png.mjs');
const frame=createFrame(256,256),p=painterFor(frame);
const paper=['#e1d2c1','#c8bcaf','#a7a6ad','#777d91','#464b64','#252a41'].map(hex);
// A photo with irregular paper edges and two missing faces, rather than a bright rectangular billboard.
p.poly([[3,3],[28,1],[47,5],[73,2],[95,5],[116,2],[118,35],[115,60],[119,91],[116,116],
 [119,145],[113,155],[90,152],[66,158],[46,153],[22,157],[1,151],[4,121],[1,96],[4,63],[0,35],[3,3]],paper[0]);
p.rect(8,10,103,131,paper[2]);p.rect(10,12,99,126,paper[1]);
for(let y=14;y<137;y++)for(let x=11;x<108;x++) {
  const h=((x*73+y*137+x*y*3)^0x713)&255;
  if(h<42)p.dot(x,y,paper[2],.45);
  if(h>225)p.dot(x,y,paper[0],.5);
}
p.poly([[11,74],[29,55],[45,60],[55,44],[77,56],[94,49],[108,61],[108,107],[11,107]],paper[2],.65);
for(let i=0;i<9;i++)p.line(11,102+i*4,108,96+i*5,paper[3],.28);
// Male coat, female dress, intertwined hands; heads obscured by thread tangles.
p.poly([[30,89],[41,83],[52,84],[62,93],[57,119],[53,132],[43,132],[44,110],[38,132],[29,131],[31,110]],paper[5]);
p.poly([[65,91],[74,84],[85,85],[91,96],[100,126],[66,127],[69,108],[63,102]],paper[4]);
p.line(54,99,68,102,paper[5]);p.line(53,100,67,103,paper[5]);
p.rect(74,125,5,9,paper[4]);p.rect(89,125,4,9,paper[4]);
for(const [cx,cy] of [[44,77],[80,78]])for(let i=0;i<12;i++) {
  const a=i*2.399963,b=(i+5)*1.72;
  p.line(cx+Math.cos(a)*8,cy+Math.sin(a)*9,cx+Math.cos(b)*8,cy+Math.sin(b)*9,paper[5],.9);
}
// Hairline scratches, folded edges and stains.
p.polyline([[7,4],[12,36],[7,68],[13,102],[8,150]],paper[0]);
p.polyline([[13,144],[48,146],[76,142],[108,147]],paper[3],.65);
p.line(18,28,25,117,paper[0],.7);p.line(98,23,89,131,paper[0],.5);
// Wood/metal trim atlas, kept away from the photograph UV island.
p.rect(128,0,64,128,hex('#28283a'));
for(let x=128;x<192;x++)p.line(x,0,x,127,hex(x%7===0?'#b3a2a0':x%3===0?'#6d6278':'#403e55'));
p.line(130,0,130,127,hex('#d6c2ab'));p.line(186,0,186,127,hex('#968498'));
p.rect(128,136,120,112,paper[1]);
for(let i=0;i<1800;i++) {
 const x=128+(i*37%120),y=136+(i*61%112);p.dot(x,y,paper[2],.65);
}
p.polyline([[134,160],[161,170],[170,150],[194,165],[207,144],[237,157]],paper[4]);
p.polyline([[131,216],[161,195],[189,210],[207,191],[241,214]],paper[0]);
// A few actual transparent tears in the photograph; operate on the PixelFX frame's alpha before compositing.
for(let y=4;y<155;y++)for(let x=0;x<120;x++) {
  const tear=82+Math.round(Math.sin(y*.13)*3);
  if(y>105&&Math.abs(x-tear)<2||y>46&&y<56&&x<22)frame.color[y*256+x]=0;
}
const pixels=composite(frame,new Uint8ClampedArray(256*256*4),null);
const png=encodePNG(256,256,pixels);
const assets=join(root,'coding/src/main/resources/assets/madoka_magic');
const source=join(root,'model/atonement_gallery');mkdirSync(source,{recursive:true});
const writeModel=(name,cubes)=>{
  const model={format_version:'1.12.0','minecraft:geometry':[{description:{identifier:'geometry.'+name,
    texture_width:256,texture_height:256,visible_bounds_width:10,visible_bounds_height:8,visible_bounds_offset:[0,2.5,0]},
    bones:[{name:'root',pivot:[0,0,0],cubes}]}]};
  const json=JSON.stringify(model,null,2)+'\n';
  writeFileSync(join(source,name+'.geo.json'),json);writeFileSync(join(assets,'geo',name+'.geo.json'),json);
  writeFileSync(join(source,name+'.png'),png);writeFileSync(join(assets,'textures/entity',name+'.png'),png);
};
const faces=(uv,size)=>Object.fromEntries(['north','south','east','west','up','down'].map(face=>[face,{uv,uv_size:size}]));
const wood=(origin,size,rotation,pivot)=>({origin,size,uv:faces([128,0],[32,16]),...(rotation?{rotation,pivot}: {})});
const photo=(origin,size,uv=[0,0],uvSize=[120,160])=>({origin,size,uv:faces(uv,uvSize)});
writeModel('memory_frame',[
  photo([-28,7,.5],[56,72,.1]),
  wood([-34,0,-1],[44,4,3]),wood([14,2,-1],[20,4,3],[0,0,-10],[14,2,0]),
  wood([-34,4,-1],[4,35,3]),wood([-34,47,-1],[4,36,3],[0,0,4],[-32,47,0]),
  wood([30,4,-1],[4,65,3]),wood([-30,83,-1],[43,4,3],[0,0,-7],[-30,83,0]),
  wood([21,78,-1],[13,4,3],[0,0,18],[21,78,0]),wood([35,61,-1],[4,10,3],[0,0,-17],[35,61,0]),
  wood([-39,36,-1],[8,4,3],[0,0,-22],[-35,36,0])
]);
writeModel('memory_fragment',[
  photo([-14,0,0],[28,36,.1],[128,136],[120,112]),
  wood([-17,-2,-1],[21,3,2]),wood([-17,0,-1],[3,21,2]),
  wood([9,30,-1],[8,3,2],[0,0,-18],[9,30,0])
]);
if(process.argv[3]) {const out=resolve(process.argv[3]);mkdirSync(dirname(out),{recursive:true});writeFileSync(out,png);}
console.log('PixelFX exported photograph atlas and two low-cube-count gallery props; editable GEO sources preserved under model/atonement_gallery.');
