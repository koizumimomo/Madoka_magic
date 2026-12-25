// node coding/tools/render-maple-syrup.mjs .tmp/pixelfx-upstream
import {writeFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
const load=file=>import(pathToFileURL(resolve(process.argv[2],file)).href);
const {createFrame, painterFor, hex, composite}=await load('src/core/index.js');
const {encodePNG}=await load('tools/lib/png.mjs');
const f=createFrame(32,32), p=painterFor(f);
const [outline,glass,white,cork,amber,light,red,dark,cream]=
    ['33182d','ba91a3','fff8d7','965232','d55918','ffac2f','d83127','821931','ffd992'].map(hex);
const band=(y,x,w,h,c)=>p.rect(x,y,w,h,c);
const body=[[11,3,10,8],[9,6,14,3],[9,10,14,3],[6,12,20,3],[4,14,24,13],[6,26,20,3],[9,28,14,2]];
for(const [x,y,w,h] of body)band(y-1,x-1,w+2,h+2,outline);
for(const [x,y,w,h] of body)band(y,x,w,h,glass);
band(3,11,10,3,cork);band(3,11,8,1,cream);band(5,11,10,1,outline);
band(6,9,14,2,white);band(7,17,5,1,glass);band(9,10,12,2,dark);band(9,11,9,1,red);
band(13,7,18,15,dark);band(15,5,22,11,dark);band(13,7,16,13,amber);
band(14,6,18,8,light);band(12,9,12,1,cream);band(14,6,1,6,white);
band(16,5,1,2,white);band(26,8,11,1,light);band(28,9,10,1,white);
band(23,25,1,2,cream);band(20,26,1,2,white);
p.poly([[9,17],[12,15],[20,15],[23,17],[23,22],[20,25],[11,25],[9,22]],cream);
const leaf=[[16,14],[18,18],[20,17],[19,20],[22,19],[21,21],[17,23],[16,25],[15,23],[10,21],[10,19],[13,20],[12,17],[14,18]];
p.poly(leaf,dark);p.poly(leaf.map(([x,y])=>[x,y-1]),red);
p.line(16,17,16,24,dark);p.line(13,19,16,21,dark);p.line(19,19,16,21,dark);
writeFileSync(new URL('../src/main/resources/assets/madoka_magic/textures/item/maple_syrup.png',import.meta.url),
    encodePNG(32,32,composite(f,new Uint8ClampedArray(4096),null)));
