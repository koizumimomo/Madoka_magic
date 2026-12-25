// Original fine-line PixelFX rain sigil. Usage: node tools/render-silver-rain-circle.mjs <PixelFX checkout> [preview.png]
import {mkdirSync,writeFileSync} from 'node:fs';
import {dirname,resolve,join} from 'node:path';
import {fileURLToPath,pathToFileURL} from 'node:url';

const upstream=resolve(process.argv[2]);
const load=p=>import(pathToFileURL(join(upstream,p)).href);
const {createFrame,painterFor,composite,hex}=await load('src/core/index.js');
const {encodePNG}=await load('tools/lib/png.mjs');
const size=512,c=255.5,tau=Math.PI*2;
const frame=createFrame(size,size),p=painterFor(frame);
const silver=hex('#C4EDFF'),ice=hex('#5CA9DF'),blue=hex('#3F7CB7'),lilac=hex('#A59AD8');
const point=(r,a)=>[c+r*Math.cos(a),c+r*Math.sin(a)];
const ring=(r,w,color,a=1)=>p.ring(c,c,r,w,color,a);
const line=(a,b,color,alpha=1)=>p.line(...a,...b,color,alpha);
const polygon=(n,r,phase,color,alpha=1,step=1)=>{
  for(let i=0;i<n;i++)line(point(r,phase+i*tau/n),point(r,phase+(i+step)*tau/n),color,alpha);
};
function star(x,y,r,color) {
  p.polyline([[x,y-r],[x+r*.22,y-r*.22],[x+r,y],[x+r*.22,y+r*.22],[x,y+r],
    [x-r*.22,y+r*.22],[x-r,y],[x-r*.22,y-r*.22],[x,y-r]],color);
}

// Concentric hairlines, separated by open bands rather than solid annuli.
for(const [r,w,color,a] of [[247,2,ice,1],[243,1,silver,.9],[231,1,ice,.9],[218,2,ice,.95],
  [194,1,ice,.8],[189,1,blue,.7],[158,2,ice,.9],[152,1,lilac,.65],[111,1,blue,.6],[76,2,ice,.95],
  [71,1,blue,.75],[42,1,ice,.9]])ring(r,w,color,a);
for(let i=0;i<120;i++) {
  const a=i*tau/120-Math.PI/2;
  line(point(i%5?235:232,a),point(241,a),i%5?blue:silver,i%5?.65:.95);
}
// Twenty-four custom radial glyphs: branched stems, diamonds and deliberately broken strokes.
for(let i=0;i<24;i++) {
  const a=i*tau/24-Math.PI/2;
  const local=(x,y)=>[c+Math.cos(a)*(205+y)-Math.sin(a)*x,c+Math.sin(a)*(205+y)+Math.cos(a)*x];
  const stroke=(x,y,xx,yy)=>line(local(x,y),local(xx,yy),i%3?ice:lilac,.88);
  stroke(0,-7,0,7);stroke(0,-3,-4,-6);stroke(0,2,4,-1);
  if(i%3===0){stroke(-4,1,0,5);stroke(0,5,4,1);stroke(4,1,0,-3);stroke(0,-3,-4,1);}
  else if(i%3===1){stroke(-4,5,4,5);stroke(-3,-2,-3,2);stroke(-3,2,0,0);}
  else {stroke(-4,0,4,0);stroke(0,7,4,3);stroke(-4,-5,1,-5);}
}
// Interlaced triangle/hexagon tracery and a twelve-point rosette.
polygon(6,187,-Math.PI/2,blue,.62);
polygon(3,157,-Math.PI/2,ice,.72);
polygon(3,157,Math.PI/2,lilac,.68);
polygon(12,110,0,blue,.62,5);
for(let i=0;i<8;i++) {
  const a=i*tau/8-Math.PI/2;
  const [x,y]=point(173,a);star(x,y,i%2?4:7,i%2?ice:silver);
  line(point(119,a),point(147,a),blue,.65);
}
// Eight tears occupy the quieter inner band. Their outlines remain one pixel wide.
for(let i=0;i<8;i++) {
  const a=i*tau/8+Math.PI/8;
  const local=(x,y)=>[c+Math.cos(a)*(133+y)-Math.sin(a)*x,c+Math.sin(a)*(133+y)+Math.cos(a)*x];
  p.polyline([[0,-8],[-4,-1],[-4,3],[0,6],[4,3],[4,-1],[0,-8]].map(([x,y])=>local(x,y)),ice,.85);
  const [x,y]=local(0,1);p.dot(x,y,silver,.9);
}
for(let i=0;i<32;i++) {const a=i*tau/32;p.dot(...point(83,a),ice,.85);}
// Crescent petals orbit a small hollow four-point star; no filled central wedge.
for(let i=0;i<4;i++) {
  const a=i*Math.PI/2;
  const [x,y]=point(27,a);p.arc(x,y,18,1,a+.2,a+Math.PI*1.8,blue,.85);
}
star(c,c,27,silver);star(c,c,12,lilac);
ring(5,1,silver);

const pixels=composite(frame,new Uint8ClampedArray(size*size*4),null);
// A separate PixelFX soft-light pass keeps the crisp sigil intact. Its RGB is premultiplied for ONE/ONE blending.
const glowFrame=createFrame(size,size),glowPainter=painterFor(glowFrame),glowColor=hex('#C6EAFF');
for(let y=0;y<size;y++)for(let x=0;x<size;x++) {
  if(pixels[(y*size+x)*4+3]>128)glowPainter.disc(x+.5,y+.5,5.5,glowColor,d=>.2*(1-d)*(1-d));
}
const glow=composite(glowFrame,new Uint8ClampedArray(size*size*4),null);
for(let i=0;i<glow.length;i+=4) {
  const a=glow[i+3]/255;
  for(let ch=0;ch<3;ch++)glow[i+ch]=Math.round(glow[i+ch]*a);
}
const root=resolve(dirname(fileURLToPath(import.meta.url)),'..');
const output=join(root,'src/main/resources/assets/madoka_magic/textures/particle/silver_rain_circle.png');
writeFileSync(output,encodePNG(size,size,pixels));
writeFileSync(output.replace('.png','_glow.png'),encodePNG(size,size,glow));
if(process.argv[3]) {
  const preview=resolve(process.argv[3]);mkdirSync(dirname(preview),{recursive:true});
  const bg=new Uint8ClampedArray(pixels.length);
  for(let i=0;i<pixels.length;i+=4) {
    const a=pixels[i+3]/255;
    for(let ch=0;ch<3;ch++)bg[i+ch]=Math.min(255,Math.round(pixels[i+ch]*a+[16,22,37][ch]*(1-a)+glow[i+ch]*.85));
    bg[i+3]=255;
  }
  writeFileSync(preview,encodePNG(size,size,bg));
}
console.log(`PixelFX wrote original ${size}x${size} transparent fine-line rain circle.`);
