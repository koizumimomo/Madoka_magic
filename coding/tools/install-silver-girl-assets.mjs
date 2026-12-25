import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

// Preserve the supplied model pack; only the runtime animation receives the combined sitting cry.
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..');
const source=path.join(root,'model/silver_oc/actions');
const assets=path.join(root,'coding/src/main/resources/assets/madoka_magic');
for(const [src,dest] of [['silver_oc.geo.json','geo/silver_girl.geo.json'],['silver_oc.png','textures/entity/silver_girl.png']]) {
  fs.copyFileSync(path.join(source,src),path.join(assets,dest));
}
const data=JSON.parse(fs.readFileSync(path.join(source,'silver_oc.animation.json'),'utf8').replace(/^\uFEFF/,''));
const sit=data.animations['animation.silver_oc.sit'].bones;
const cry=structuredClone(data.animations['animation.silver_oc.cover_cry']);
for(const [bone,channels] of Object.entries(sit)) {
  if(bone==='hips'||/^(leg_|shin_|foot_|skirt|garment_)/.test(bone))cry.bones[bone]=structuredClone(channels);
}
// W-sit: knees open in front, shins fold back outside the hips. Keep the soles horizontal.
const multiply=(a,b)=>a.map(row=>b[0].map((_,c)=>row.reduce((v,n,k)=>v+n*b[k][c],0)));
const transpose=m=>m[0].map((_,i)=>m.map(row=>row[i]));
function rotation([x,y,z]) {
  [x,y,z]=[-x,-y,z].map(v=>v*Math.PI/180);
  const rx=[[1,0,0],[0,Math.cos(x),-Math.sin(x)],[0,Math.sin(x),Math.cos(x)]];
  const ry=[[Math.cos(y),0,Math.sin(y)],[0,1,0],[-Math.sin(y),0,Math.cos(y)]];
  const rz=[[Math.cos(z),-Math.sin(z),0],[Math.sin(z),Math.cos(z),0],[0,0,1]];
  return multiply(multiply(rz,ry),rx);
}
function euler(m) {
  return [-Math.atan2(m[2][1],m[2][2]),-Math.asin(Math.max(-1,Math.min(1,-m[2][0]))),Math.atan2(m[1][0],m[0][0])]
    .map(v=>Number((v*180/Math.PI).toFixed(4)));
}
cry.bones.hips={position:[0,-8.2,0]};
for(const [side,sign] of [['l',1],['r',-1]]) {
  // Gecko mirrors the model's X pivots; reverse Y/Z here so the knees move outward, not toward each other.
  const thigh=[-80,-42*sign,0],shin=[169,0,58*sign];
  cry.bones['leg_'+side]={rotation:thigh,position:[0,0,0],scale:[1,1,1]};
  cry.bones['shin_'+side]={rotation:shin,scale:[1,1,1]};
  const world=multiply(rotation(thigh),rotation(shin));
  cry.bones['foot_'+side]={rotation:euler(multiply(transpose(world),rotation([0,-150*sign,0]))),position:[0,0,0],scale:[1,1,1]};
}
for(const channel of ['position','rotation']) {
  const base=Array.isArray(sit.torso[channel])?sit.torso[channel]:Object.values(sit.torso[channel])[0];
  const plus=vector=>vector.map((v,i)=>Number((v+base[i]).toFixed(6)));
  const track=cry.bones.torso[channel]??[0,0,0];
  cry.bones.torso[channel]=Array.isArray(track)?plus(track):Object.fromEntries(Object.entries(track).map(([time,v])=>[time,plus(v)]));
}
data.animations['animation.silver_oc.sit_cry']=cry;
fs.writeFileSync(path.join(assets,'animations/silver_girl.animation.json'),JSON.stringify(data));
console.log('Installed original model/texture and nine animations including W-sitting cry.');
