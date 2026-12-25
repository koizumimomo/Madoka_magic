// Original PixelFX assets for Bei Xiaoai's denial nature.
// node tools/render-denial-form.mjs <PixelFX checkout> <preview directory> [revision]
import {mkdirSync,writeFileSync} from 'node:fs';
import {dirname,resolve,join} from 'node:path';
import {fileURLToPath,pathToFileURL} from 'node:url';

const upstream=resolve(process.argv[2]),preview=resolve(process.argv[3]);
const revision=Number(process.argv[4]??3);
const {createFrame,painterFor,composite,hex}=await import(pathToFileURL(join(upstream,'src/core/index.js')).href);
const {encodePNG}=await import(pathToFileURL(join(upstream,'tools/lib/png.mjs')).href);
const root=resolve(dirname(fileURLToPath(import.meta.url)),'..');
const assets=join(root,'src/main/resources/assets/madoka_magic');
mkdirSync(preview,{recursive:true});
const C={white:hex('#F5F0FF'),silver:hex('#C8D9FA'),lilac:hex('#B69CE5'),blue:hex('#779EC9'),dark:hex('#62547F')};
const tau=Math.PI*2;
const rgba=f=>composite(f,new Uint8ClampedArray(f.w*f.h*4),null);
const save=(path,w,h,pixels)=>writeFileSync(path,encodePNG(w,h,pixels));
function sigil(draft) {
  const size=512,c=255.5,f=createFrame(size,size),p=painterFor(f);
  const point=(r,a)=>[c+r*Math.cos(a),c+r*Math.sin(a)];
  const line=(a,b,color=C.silver)=>p.line(...a,...b,color);
  const arc=(r,a,b,color=C.silver,w=1)=>p.arc(c,c,r,w,a,b,color);
  // Eight open gates leave unmistakable gaps through every outer ring.
  for(let i=0;i<8;i++) {
    const a=i*tau/8,gap=draft===0?.075:draft===1?.13:.18;
    for(const [r,color,w] of [[229,C.lilac,1],[223,C.white,2],[209,C.blue,1],[192,C.silver,1]]) {
      arc(r,a+gap,a+tau/8-gap,color,w);
    }
    const local=(x,y)=>[c+Math.cos(a)*(202+y)-Math.sin(a)*x,c+Math.sin(a)*(202+y)+Math.cos(a)*x];
    for(const side of [-1,1])p.polyline([[side*9,-16],[side*9,12],[side*17,20]].map(([x,y])=>local(x,y)),C.white);
    line(point(237,a-.025),point(243,a),C.lilac);line(point(243,a),point(237,a+.025),C.lilac);
    // Edge marks turn outward; there is no enclosing solid disk.
    for(let j=1;j<8;j++) {
      const b=a+j*tau/64;
      line(point(212,b),point(j%2===0?218:215,b),j%2===0?C.silver:C.blue);
    }
  }
  for(let i=0;i<4;i++) {
    const a=i*tau/4+tau/8;
    for(const r of [155,162])arc(r,a+.14,a+tau/4-.14,r===155?C.white:C.lilac);
    const local=(x,y)=>[c+Math.cos(a)*(139+y)-Math.sin(a)*x,c+Math.sin(a)*(139+y)+Math.cos(a)*x];
    p.polyline([[-16,12],[-16,-8],[0,-19],[16,-8],[16,12]].map(([x,y])=>local(x,y)),C.silver);
    p.polyline([[-8,8],[-8,-3],[0,-9],[8,-3],[8,8]].map(([x,y])=>local(x,y)),C.lilac);
    for(const r of [121,126])line(point(r,a-.07),point(r,a+.07),C.white);
  }
  // Lattice linking the inner gates, deliberately quieter than the boundary.
  for(let i=0;i<8;i++) {
    const a=i*tau/8;
    line(point(115,a),point(115,a+3*tau/8),C.blue);
    arc(103,a+.08,a+tau/8-.08,C.lilac);
  }
  // A closed threshold inside a split diamond is the identifying refusal seal.
  p.polyline([[c-39,c-8],[c-39,c-35],[c,c-69],[c+39,c-35],[c+39,c-8]],C.white);
  p.polyline([[c-39,c+8],[c-39,c+35],[c,c+69],[c+39,c+35],[c+39,c+8]],C.white);
  p.polyline([[c-23,c+37],[c-23,c-25],[c,c-43],[c+23,c-25],[c+23,c+37]],C.lilac);
  p.line(c,c-31,c,c+34,C.silver);
  p.line(c-52,c-3,c+52,c-3,C.white);p.line(c-52,c+3,c+52,c+3,C.lilac);
  if(revision>=2) {
    for(let i=0;i<8;i++) {
      const a=i*tau/8+tau/16;
      const local=(x,y)=>[c+Math.cos(a)*(178+y)-Math.sin(a)*x,c+Math.sin(a)*(178+y)+Math.cos(a)*x];
      p.polyline([[-4,-5],[-4,5],[4,5],[4,-1],[0,-1],[0,-5]].map(([x,y])=>local(x,y)),C.lilac);
      p.dot(...point(89,a),C.white);
    }
  }
  return f;
}
function mote(kind,phase=0) {
  const f=createFrame(32,32),p=painterFor(f),c=15.5;
  const line=(a,b,color)=>p.line(a[0],a[1],b[0],b[1],color);
  if(kind===0) {
    p.arc(c,c,10,2,.3+phase,Math.PI-.3+phase,C.lilac);
    p.arc(c,c,10,2,Math.PI+.3+phase,tau-.3+phase,C.silver);
    p.line(3,15,28,15,C.white);p.line(4,17,27,17,C.blue);
  } else if(kind===1) {
    for(const sign of [-1,1]) {
      p.polyline([[c+sign*4,4],[c+sign*4,22],[c+sign*10,28]],C.white);
      p.polyline([[c+sign*7,4],[c+sign*7,20],[c+sign*12,25]],C.lilac);
    }
    p.line(3,11,28,11,C.blue);p.line(10,13,21,13,C.silver);
  } else {
    p.polyline([[5,13],[5,10],[16,2],[26,10],[26,13]],C.white);
    p.polyline([[5,19],[5,22],[16,30],[26,22],[26,19]],C.lilac);
    line([2,16],[29,16],C.silver);p.line(16,8,16,24,C.blue);
    p.rect(14,14,4,4,C.white);
  }
  if(revision>=3) {
    // Small bright cuts prevent the three silhouettes collapsing at game scale.
    p.rect(3,14,2,2,C.white);p.rect(27,14,2,2,C.white);
  }
  return f;
}
function glow(pixels,size) {
  const f=createFrame(size,size),p=painterFor(f);
  for(let y=0;y<size;y++)for(let x=0;x<size;x++)if(pixels[(y*size+x)*4+3]>128)
    p.disc(x+.5,y+.5,revision>=3?4.5:5.5,C.lilac,d=>.16*(1-d)*(1-d));
  const out=rgba(f);
  for(let i=0;i<out.length;i+=4)for(let ch=0;ch<3;ch++)out[i+ch]=Math.round(out[i+ch]*out[i+3]/255);
  return out;
}
const drafts=[0,1,2].map(sigil),selected=rgba(drafts[1]),light=glow(selected,512);
save(join(assets,'textures/particle/denial_circle.png'),512,512,selected);
save(join(assets,'textures/particle/denial_circle_glow.png'),512,512,light);
for(let i=0;i<3;i++)save(join(assets,`textures/particle/denial_sigil_${i}.png`),32,32,rgba(mote(i)));
writeFileSync(join(assets,'particles/denial_sigil.json'),JSON.stringify({textures:[0,1,2].map(i=>`madoka_magic:denial_sigil_${i}`)},null,2)+'\n');
const contact=new Uint8ClampedArray(1536*592*4);
for(let i=0;i<contact.length;i+=4){contact.set([18,20,35,255],i);}
function blit(pixels,w,h,dx,dy,scale=1,additive=null) {
  for(let y=0;y<h*scale;y++)for(let x=0;x<w*scale;x++) {
    const src=(Math.floor(y/scale)*w+Math.floor(x/scale))*4,dst=((dy+y)*1536+dx+x)*4,a=pixels[src+3]/255;
    for(let ch=0;ch<3;ch++)contact[dst+ch]=Math.min(255,Math.round(pixels[src+ch]*a+contact[dst+ch]*(1-a)+(additive?.[src+ch]??0)*.8));
  }
}
drafts.forEach((f,i)=>blit(rgba(f),512,512,i*512,0,1,i===1?light:null));
for(let i=0;i<3;i++)blit(rgba(mote(i)),32,32,512+i*90+100,520,2);
save(join(preview,`denial-drafts-r${revision}.png`),1536,592,contact);
console.log(`PixelFX: three boundary-circle drafts, selected open gates; 3 transparent 32px sigils; revision ${revision}.`);
