// node coding/tools/render-ovation-callers.mjs .tmp/pixelfx-upstream
import {mkdirSync,writeFileSync} from 'node:fs';
import {resolve,dirname} from 'node:path';
import {pathToFileURL,fileURLToPath} from 'node:url';
const load=s=>import(pathToFileURL(resolve(process.argv[2],s)).href);
const {createFrame,painterFor,composite,hex}=await load('src/core/index.js');
const {encodePNG}=await load('tools/lib/png.mjs');
const dest=fileURLToPath(new URL('../src/main/resources/assets/madoka_magic/textures/',import.meta.url));
function save(f,w,h,file) {
    const path=resolve(dest,file);
    mkdirSync(dirname(path),{recursive:true});
    writeFileSync(path,encodePNG(w,h,composite(f,new Uint8ClampedArray(w*h*4),null)));
}
const [ink,shadow,velvet,ribbon,ruby,pink,blush,cream,foil,light,cyan,blue,gloom]=
    ['180f21','301d38','58304a','861e46','da345d','ff7391','ffabb4','ffdfb6','ed985d','fff9d8','85f9f4','3098b7','513956'].map(hex);
// Original ticket usher in the 64x64 wide-arm humanoid layout.
const skin=createFrame(64,64), p=painterFor(skin);
p.rect(0,0,32,16,ink);
for (let x=0;x<32;x+=4) p.rect(x,8,2,7,shadow);
p.rect(0,9,32,1,ribbon);
p.rect(8,8,8,7,cream);
p.rect(9,15,6,1,foil);
p.rect(9,10,2,2,ink);p.rect(13,10,2,2,ink);
p.rect(9,12,1,1,pink);p.rect(14,12,1,1,pink);
p.line(11,14,12,14,ruby);p.dot(10,13,ruby);p.dot(13,13,ruby);
p.rect(32,8,32,1,foil);p.rect(32,9,32,1,ribbon);
p.rect(43,8,2,1,light);p.dot(44,9,foil);
p.rect(16,16,24,16,shadow);
p.rect(16,20,24,1,ribbon);p.rect(16,28,24,2,ruby);p.rect(16,30,24,1,foil);
p.poly([[20,20],[27,20],[24,26],[23,26]],cream);
p.line(20,21,23,26,foil);p.line(27,21,24,26,foil);
p.rect(23,20,2,5,ruby);p.rect(21,21,6,2,ribbon);p.rect(23,21,2,1,pink);
p.rect(23,28,2,2,light);
p.rect(33,21,6,6,ink);p.line(35,21,35,26,foil);p.line(33,23,37,23,light);
for(const [u,v,arm] of [[40,16,true],[32,48,true],[0,16,false],[16,48,false]]) {
    p.rect(u,v,16,16,ink);
    for(let i=0;i<4;i++)p.rect(u+i*4,v+4,2,9,shadow);
    p.rect(u,v+4,16,1,arm?ruby:velvet);p.rect(u,v+5,16,1,arm?foil:shadow);
    p.rect(u,v+11,16,1,ribbon);p.rect(u,v+12,16,1,foil);
    if(arm)p.rect(u,v+13,16,3,cream);
}
save(skin,64,64,'entity/ovation_caller.png');
// Each fan is also its HUD symbol. The two faces share a gilt edge and a crimson tassel.
const atlas=createFrame(192,32),q=painterFor(atlas);
function jewel(u,y,c) {
    q.line(u-3,y,u+3,y,c);q.line(u,y-4,u,y+4,c);q.rect(u-1,y-1,3,3,c);
}
for(let i=0;i<3;i++) {
    const o=i*32, c=i===2?cyan:blush;
    q.rect(o+14,19,4,10,ink);q.rect(o+15,19,2,9,foil);
    q.line(o+15,28,o+12,30,ruby);q.line(o+16,28,o+19,30,ruby);
    if(i===0) {
        q.poly([[o+9,5],[o+21,3],[o+18,23],[o+14,23]],ink);
        q.poly([[o+11,6],[o+20,5],[o+17,22],[o+15,22]],gloom);
        q.line(o+14,6,o+16,21,foil);q.rect(o+13,15,6,3,ribbon);
    } else {
        const base=i===1?ruby:blue;
        for(let y=0;y<25;y++)for(let x=0;x<32;x++) {
            const dx=x-15.5,dy=23-y,r=Math.hypot(dx,dy),a=Math.atan2(dx,dy);
            if(r>21||r<2||Math.abs(a)>1.08)continue;
            let color=r>19.7||Math.abs(a)>1?ink:r>18.5||r<5?foil:r>16.7?light:
                Math.cos(a*26)>.78?base:c;
            if(r<10 && Math.abs(Math.sin(a*13))<.38)color=ink;
            q.dot(o+x,y,color);
        }
        for(const x of [11,19])q.rect(o+x,8,2,3,ink);
        const y=i===1?14:12;
        q.rect(o+14,y,4,1,ink);
        for(const x of [13,18])q.dot(o+x,13,ink);
        jewel(o+16,21,light);
    }
}
for (let i=3;i<=4;i++){
    const x=i*32+16;
    q.poly([[x,2],[x+10,16],[x,30],[x-10,16]],ink);
    q.poly([[x,5],[x+8,16],[x,27],[x-8,16]],i===4?foil:gloom);
    jewel(x,16,i===4?light:ink);
}
q.rect(163,6,26,20,ink);q.rect(165,8,22,16,foil);q.rect(167,10,18,12,cream);
for(let y=9;y<24;y+=4)q.rect(181,y,2,2,ribbon);
jewel(174,16,ruby);
save(atlas,192,32,'gui/ovation_fans.png');
