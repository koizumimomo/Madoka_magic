// node coding/tools/render-ovation.mjs .tmp/pixelfx-upstream
// One PixelFX atlas, editable Bedrock geometry and GeckoLib animations.
import {mkdirSync, writeFileSync} from 'node:fs';
import {dirname, resolve, join} from 'node:path';
import {fileURLToPath, pathToFileURL} from 'node:url';
const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
const load = file => import(pathToFileURL(join(resolve(process.argv[2]),file)).href);
const {createFrame, painterFor, composite, hex} = await load('src/core/index.js');
const {mix, scale} = await load('src/core/color.js');
const {encodePNG} = await load('tools/lib/png.mjs');
const assets = join(root,'coding/src/main/resources/assets/madoka_magic');
function save(path, data) {
    mkdirSync(dirname(path),{recursive:true});
    writeFileSync(path,data);
}
function exportModel(path, data) {
    save(join(assets,path),data);
    save(join(root,'model/ovation',path.split('/').at(-1)),data);
}
function png(frame,size) {
    return encodePNG(size,size,composite(frame,new Uint8ClampedArray(size*size*4),null));
}
const frame = createFrame(256,256), p = painterFor(frame);
const pi = Math.PI, rad = pi/180, {cos,sin,hypot,abs,min,max} = Math;
const noise = (x,y) => (Math.imul((x*4711 ^ y*9211) + 111,0x97a13d) >>> 24)/256;
const tile = (rect,shader) => {
    const [u,v,w,h] = rect;
    for (let y=0;y<h;y++) for (let x=0;x<w;x++) {
        const c = shader(x+.5,y+.5,noise(x,y),w,h);
        if (c) p.dot(u+x,v+y,hex(c));
    }
    return rect;
};
const metal = ['191421','342434','58404b','90665e','c89175'].map(hex);
const gold = ['572c30','92513e','d88c58','ffce83','fff4bb'].map(hex);
const wine = ['1b101f','3b1429','741b39','b22e43','ff8568'].map(hex);
// Distressed gilt foil. The narrow top gap supports a separate star.
const halo = tile([0,0,160,160],(x,y,n)=>{
    const dx=x-80,dy=y-80,d=hypot(dx,dy),t=Math.atan2(dx,-dy),a=abs(t);
    const width=3.2+7.6*sin(t)**2;
    if (d>79.5 || d<79.5-width || a>2.59 || a<.025 ||
        abs(a-.62-.05*(d-76))<.035 || abs(a-2.12+.033*(d-75))<.086 ||
        (n<.17 && d<81-width)) return;
    if(d>=78.1 || d<80.8-width)return gold[4];
    return mix(gold[1],gold[3],.52+n*.41+.16*sin(t*14)+.12*cos(d*4));
});
const star = tile([228,0,28,28], (x,y,n)=>{
    const r=(abs(x-14)**.48+abs(y-14)**.48)**(1/.48);
    if(r<16)return r>14?gold[2]:r>10?gold[3]:hex('fffbe1');
});
const lens = tile([162,0,64,64],(x,y,n)=>{
    x-=32;y-=32;const r=hypot(x,y);
    if(r>32)return;
    if(r>26)return r>30?metal[0]:r>29?metal[3]:r>27?metal[1]:gold[1];
    return mix(hex('271a28'),hex('ffb566'),.95-r/28+n*.085+(.04*cos(r*1.4))+(x+y<-23?.12:0));
});
const rose = tile([163,65,52,48],(x,y,n)=>{
    x-=26;y=(y-23)*1.15;
    const t=Math.atan2(y,x),r=hypot(x,y);
    if(r>24+sin(t*7)*2) return;
    const edge=(r+1.6*sin(t*5+r*.26)+2*t/pi+12)%6;
    return edge<1.3?wine[1]:edge>5?wine[4]:mix(wine[2],wine[3],edge*.25-y/48+n*.15);
});
const bow = tile([161,114,64,46],(x,y,n)=>{
    const t=x/64,f=(y-23+5*t)/(7+17*t);
    if(abs(f)>1 || x>62-6*Math.cos((y-19)/7))return;
    const l=Math.cos(7*f+.3)*.2+abs(f)*.54+t*.19+n*.12;
    return abs(f)>.92?hex('b66b77'):mix(hex('1b101f'),hex('744560'),l);
});
// Both sides share the same torn corners and six actual punched holes.
function ticket(u, paper, ink, smile, topWidth) {
    return tile([u,162,40,68], (x,y,n)=>{
        const f=y/68,dx=x-20,w=19.9*(topWidth+(1-topWidth)*f),a=dx*19.9/w;
        const edge=min(w-abs(dx),y,68-y);
        if(edge<0 || hypot(20-abs(a),min(y,68-y))<4 ||
            min(y,68-y)<.7+1.2*cos(x*1.39)+n || hypot(abs(a)-10,min(y,68-y)-7)<2.2 ||
            hypot(a,min(y,68-y)-7)<2.2)return;
        const tint=.61+f*.32+.06*cos(a*.35)+.04*cos(y*.25)+n*.12;
        if(edge<.92)return mix(hex(paper),hex('fff2cb'),.42);
        if(abs(a)>17.2 && abs(a)<18.5 || abs(y-12)<.55 || abs(y-56)<.55)
            return mix(hex(paper),hex(ink),.49);
        const v=(y-(smile?36:42))*(smile?1:-1);
        if(abs(hypot(a,v+3)-10)<1.85 && v>0)return hex(ink);
        return scale(hex(paper),tint);
    });
}
const pink=ticket(0,'ff9da9','9e294d',true,.23);
const cream=ticket(41,'ffd2b8','a64360',false,.64);
const plum=ticket(82,'aa6682','542039',false,.74);
const train=ticket(123,'63334f','301629',false,.65);
function band(box,colors) {
    return tile(box,(x,y,n,w,h)=>{
        const edge=min(x,w-x,y,h-y);
        if(edge<1)return colors[0];
        if(edge<2)return colors[3];
        const sheen=cos(2*pi*(x/w-.3));
        return mix(colors[1],colors[2],.52+.47*sheen+n*.16);
    });
}
const iron=band([164,162,24,48],metal);
const brass=band([189,162,16,32],gold);
const velvet=band([206,162,24,40],['330f25','8d1733','da4154','ff7c75'].map(hex));
const ivory=band([231,162,24,42],['8f555b','d19b95','fff6e6','fff2dd'].map(hex));
const ebony=band([164,211,32,32],['090712','140e19','28202c','594053'].map(hex));
const ribbon=band([197,211,24,44],['210e21','30162c','643950','a8616c'].map(hex));
const panel=band([222,211,32,32],metal);
const taffeta=tile([0,232,48,24],(x,y,n)=>{
    const wave=cos((x+y*.25)*pi/8);
    if(y>22+wave) return;
    return mix(hex('270f25'),hex('a74e66'),.34+.25*wave+n*.09+y/100);
});
exportModel('textures/entity/ovation.png',png(frame,256));


// Model coordinates are in sixteenths of a block. Front faces north (-Z).
const bones=[], zero=[0,0,0];
const round=a=>a.map(v=>Math.round(v*1000)/1000);
function bone(name,parent,pivot,rotation) {
    const b={name,parent:parent?.name,pivot:round(pivot),rotation,cubes:[]};
    bones.push(b);
    return b;
}
function face([x,y,w,h],mirror=false) {
    return {uv:[mirror?x+w:x,y],uv_size:[mirror?-w:w,h]};
}
function cube(b,center,size,tex,rotation,pivot=center) {
    const uv=Array.isArray(tex)
        ? Object.fromEntries(['north','south','east','west','up','down'].map(side=>[side,face(tex)]))
        : tex;
    const c={origin:round(center.map((v,i)=>v-size[i]/2)), size:round(size), uv};
    if(rotation){c.rotation=round(rotation);c.pivot=round(pivot);}
    b.cubes.push(c);
    return c;
}
const sheet=(b,center,w,h,tex,rotation,back=tex,mirror=false)=>
    cube(b,center,[w,h,.1],{north:face(tex,mirror),south:face(back,!mirror)},rotation);
function rod(b,a,z,width,tex,depth=width) {
    const [dx,dy,dz]=z.map((v,i)=>v-a[i]),len=hypot(dx,dy,dz);
    cube(b,a.map((v,i)=>(v+z[i])/2),[width,len,depth],tex,
        [-Math.asin(dz/len)/rad,0,Math.atan2(dx,dy)/rad]);
}
const base=bone('stand',null,zero);
const body=bone('curtsy',base,[0,59,0]);
const crown=bone('gilt',body,[0,80,4]);
sheet(crown,[0,79.7,4.8],33,32,halo);
sheet(bone('shine_crown',crown,[0,93,4]),[0,93,4.5],4.5,5.7,star);
const head=bone('neck',body,[0,65,0]);
const lamp=bone('lamp',head,[0,81,0],[5,0,-13]);
cube(lamp,[0,81,0],[8.5,8.5,8.5],iron);
cube(lamp,[0,81,4.8],[7.3,7.3,2.4],ebony);
for(let i=-2;i<=2;i++)cube(lamp,[0,81+i*1.1,6.2],[6,.44,.5],iron);
cube(lamp,[0,81,-4.65],[9.3,9.3,1.15],panel);
const eye=bone('shine_eye',lamp,[0,81,-5.3]);
sheet(eye,[0,81,-5.45],8.75,8.75,lens);
sheet(bone('shine_pupil',eye,[0,81,-5.5]),[0,81.25,-5.79],6.4,7.25,star);
for(const sign of [-1,1]) {
    const hinge=bone(sign>0?'east_door':'west_door',lamp,[4.62*sign,81,-4.5],[0,sign*14,0]);
    cube(hinge,[4.72*sign,81,-4.5],[.85,5.5,.8],ebony);
    cube(hinge,[7.36*sign,81,-4.5],[4.95,6.1,.36],panel);
    const flap=bone(sign>0?'visor':'chin',lamp,[0,81+4.6*sign,-4.55],[sign*32,0,0]);
    cube(flap,[0,81+4.6*sign,-4.55],[5.8,.66,.68],iron);
    cube(flap,[0,81+6.25*sign,-4.55],[6.65,3.3,.32],panel);
    for(const v of [-1,1])cube(lamp,[sign*4,81+v*4,-5.3],[.43,.43,.23],brass);
}
cube(head,[.5,71,0],[1.65,15,1.6],iron);
cube(head,[.5,76,0],[4,2.6,4],ebony);
cube(head,[.5,74.6,0],[2.4,.9,2.4],iron);
for(const points of [
    [[-4,79,1],[-5.8,75,0],[-4.9,71,-1],[-2,68,-1],[-1,64,0]],
    [[-5,79,1],[-5,73,1],[-2.8,71,0],[-2,66,-1]],
    [[3,77,1],[1.9,74,.5],[2.1,68,0],[1,65,0]]
])for(let i=1;i<points.length;i++)rod(head,points[i-1],points[i],.23,iron);
// Three actual inclined tripod legs with lock collars and padded shoes.
cube(base,[0,45,0],[1.68,31,1.68],iron);
cube(base,[0,30,0],[4.6,4.4,4.6],ebony);
for(const foot of [[-24,1,12],[25,1,12],[3.5,1,-25]]) {
    rod(base,[0,30,0],foot,1.21,iron);
    const along=f=>foot.map((v,i)=>v*f+[0,30,0][i]*(1-f));
    rod(base,along(.89),along(.95),1.55,ebony);
    rod(base,along(.08),along(.16),1.75,iron);
    cube(base,foot,[2.2,1.75,2.4],iron);
    cube(base,[foot[0],.31,foot[2]],[3.12,.62,3.5],ebony);
}
// Dark taffeta backing sits slightly behind the individual slips of paper.
const dress=bone('skirt',body,[0,62,0]);
const curtain=bone('curtain',dress,[0,60,0]);
const tails=bone('train',dress,[0,44,0]);
function skirt(name,layer,count,topY,topR,lowerY,radius,tex,back) {
    for(let i=0;i<count;i++) {
        const angle=360*i/count,theta=angle*rad,side=abs(sin(theta));
        if(layer===3 && cos(theta)>.22)continue;
        const front=cos(theta) > (layer === 0 ? .56 : layer === 1 ? .72 : .81);
        const hub=bone(name+'_'+i,layer===3?tails:front?curtain:dress,[0,topY,0],[0,angle,0]);
        const lifted=side**5*(layer===0?2.8:layer===3?6:-2.8);
        const y=lowerY+lifted+cos(theta*5+layer)*1.15;
        const r=radius+side**3*(layer===0?2:1)+sin(theta*7+layer)*.48;
        const pitch=Math.atan2(r-topR,topY-y)/rad;
        // The folded underlayer tucks behind adjacent tiers, including at the raised sides.
        const length=hypot(r-topR,topY-y),width=2*r*Math.tan(pi/count)*1.16;
        const slip=bone(name+'_paper_'+i,hub,[0,topY,-topR],round([-pitch,0,0]));
        sheet(slip,[0,topY-length/2,-topR],width,length,tex,undefined,back);
        if(layer===3) {
            sheet(slip,[0,topY-length*.43,-topR+.64],width*.97,length*.85,taffeta);
        } else {
            const fold=bone(name+'_fold_'+i,hub,[0,y+2,-r+4.1],[-9,0,0]);
            sheet(fold,[0,y-1.7,-r+4.1],width*.93,8,taffeta);
        }
    }
}
skirt('cheer',0,18,62,4.2,47.5,24.3,pink,plum);
skirt('encore',1,20,51.5,17,39.6,27.9,cream,plum);
skirt('hush',2,22,43.5,22,32.8,30,plum,pink);
skirt('echo',3,22,37,20,14.2,29,train,plum);
const ribbonKnot=bone('bow',body,[0,65,-6]);
for(const s of [-1,1]) {
    sheet(ribbonKnot,[s*7,65,-7],13.7,10.4,bow,[0,s*7,s*6],bow,s<0);
    sheet(ribbonKnot,[s*6,64.2,-7.8],10,6.2,bow,[0,s*7,-s*7],bow,s<0);
    sheet(ribbonKnot,[s*6,59.8,-9],13,5.1,bow,[0,0,-s*41],bow,s<0);
    cube(ribbonKnot,[s*6,65,-4.2],[9,5,4.3],ribbon,[0,s*9,s*5]);
}
const flower=bone('rose',ribbonKnot,[0,65,-8]);
for(let i=0;i<8;i++) {
    const a=i*pi/4;
    cube(flower,[3*cos(a),65+2.4*sin(a),-8.6],[2.2,3,2.6],velvet,[0,0,-i*45]);
}
sheet(flower,[0,65,-10.2],10,8.4,rose);
sheet(flower,[0,65.65,-10.55],5.7,5,rose,[0,0,30]);
for(const s of [-1,1]) {
    const hand=bone(s>0?'right_glove':'left_glove',body,[s*14,59,-7]);
    const pt=(x,y,z)=>[s*x,y,z];
    const sleeve=pt(13.6,58.7,-7), wrist=pt(19.2,54.9,-10);
    rod(hand,sleeve,wrist,2.32,ivory,2.45);
    rod(hand,sleeve,pt(16.1,57,-8.28),3.44,ivory,3.35);
    rod(hand,sleeve,pt(14.2,58.29,-7.32),4.23,ivory,4.22);
    rod(hand,pt(13.5,58.77,-6.95),sleeve,3.5,ebony,3.37);
    rod(hand,pt(18.7,55.24,-9.73),wrist,2.68,ivory);
    const palm=bone(s>0?'right_palm':'left_palm',hand,wrist);
    rod(palm,wrist,pt(22.1,53.1,-10.8),2.7,ivory,1.74);
    rod(palm,pt(20,54,-11.44),pt(21.1,51.7,-12.19),.87,ivory);
    for(let i=0;i<4;i++) {
        const arc=pt(24.1-i*.36,53.1-i*.35,-11.55+i*.57);
        rod(palm,pt(21.4,53.9-i*.42,-11.42+i*.49),arc,.64,ivory);
        rod(palm,arc,pt(24.38-i*.4,51.12-i*.24,-11.65+i*.55),.6,ivory);
    }
}
// An empty miniature theatre lives inside the front of the skirt.
const theatre=bone('auditorium',body,[0,45,-12]);
cube(theatre,[0,46,-11],[20.6,22,2],ebony);
cube(theatre,[0,57.4,-12.3],[20,1,1],ribbon);
for(const s of [-1,1])sheet(theatre,[s*7,55,-13],9,4.5,bow,[0,0,-s*32],bow,s<0);
cube(theatre,[0,36.5,-16],[23,2,11],ebony);
cube(theatre,[0,44,-13.8],[15,3.4,6],panel);
for(const s of [-1,1]) {
    rod(theatre,[s*5,60,-7],[s*13.5,40,-21],1.9,ribbon);
    rod(theatre,[s*13.5,40,-21],[0,32,-24],2.1,ribbon);
    rod(theatre,[s*11,37,-21],[0,31,-24],.45,brass);
}
for(const [count,y,z] of [[3,46,-14],[5,38,-19]]) {
    for(let i=0;i<count;i++) {
        const x=(i-(count-1)/2)*4.34;
        cube(theatre,[x,y+3,z],[3.95,4.4,1.35],velvet,[9,0,0]);
        cube(theatre,[x,y+1.32,z-1.4],[3.92,1.32,3.2],velvet);
        for(const s of [-1,1])cube(theatre,[x+s*1.85,y+1.55,z-1.7],[.4,3,2.5],iron);
    }
}
sheet(bone('shine_chest',theatre,[0,34,-24]),[0,35,-24.45],6,7.6,star);
const geo={format_version:'1.12.0','minecraft:geometry':[{
    description:{identifier:'geometry.ovation',texture_width:256,texture_height:256,
        visible_bounds_width:5.5,visible_bounds_height:7,visible_bounds_offset:[0,3,0]},
    bones
}]};
exportModel('geo/ovation.geo.json',JSON.stringify(geo,null,2)+'\n');


// Each loop returns to its first frame. Entrance into a pose is blended by GeckoLib.
const anim={format_version:'1.8.0',animations:{}};
const loop=(a,b,d)=>({'0.0':a,[(d/2).toFixed(2)]:b,[d.toFixed(2)]:a});
for(const name of ['idle','open','fold','frame']) {
    const framing=name==='frame', folded=name==='fold', opening=name==='open';
    const d=framing?1.6:folded?2:4;
    const poses={
        lamp:{rotation:loop([0,-4,-2],[3,4,2],d)},
        gilt:{rotation:loop([0,0,-3],[0,0,3],d)},
        shine_pupil:{scale:loop(opening?[1.38,1.25,1]:[1,1,1],folded?[.44,.85,1]:[1.16,1.12,1],d)},
        skirt:{rotation:loop([0,-2,0],[0,2,0],d)},
        train:{rotation:loop([1,0,0],[-2,0,0],d)},
        rose:{rotation:loop([0,0,2],[0,0,-3],d)}
    };
    for(const s of [-1,1]) {
        const side=s===1?'right':'left';
        const arm=framing?[0,0,-s*130]:[0,0,-s*2];
        poses[side+'_glove']={
            rotation:loop(arm,[0,0,arm[2]+s*(framing?6:3)],d),
            position:framing?loop([-s*4,10,-2],[-s*6,11,-2],d):loop([0,0,0],[0,.85,0],d)
        };
        poses[side+'_palm']={rotation:framing?[0,0,-s*85]:[0,0,0]};
        poses[s>0?'east_door':'west_door']={rotation:[0,s*(folded?56:opening?-20:0),0]};
        poses[s>0?'visor':'chin']={rotation:[s*(folded?40:opening?-15:0),0,0]};
    }
    for(const i of [2,5,8,12,16]) {
        poses['cheer_paper_'+i]={rotation:loop([0,0,0],[folded?21:-4,0,0],d)};
    }
    anim.animations['animation.ovation.'+name]={loop:true,animation_length:d,bones:poses};
}
exportModel('animations/ovation.animation.json',JSON.stringify(anim,null,2)+'\n');


// Collectible seal and the smaller rune on the existing seed.
function seal(size,seed) {
    const f=createFrame(size,size), q=painterFor(f);
    const shade=hex('441434'),ink=hex('9b3152'),rose=hex('ff8d9b'),glint=hex('fff2bc');
    const pen=(c,x,y)=>q.dot(x+(seed?19:0),y+(seed?14:0),c);
    for(let y=0;y<32;y++)for(let x=0;x<32;x++) {
        const dx=x-15.5,dy=y-14.5,r=hypot(dx,dy);
        if(r<=13.6 && r>=10.7 && (dy<6||abs(dx)>7) && dy!==3.5)
            pen(r>12.7?shade:r>11.65?rose:ink,x,y);
        if(r<8.6)pen(r>7.2?gold[2]:r>6?ink:shade,x,y);
        if(abs(dx)**.55+abs(dy)**.55<3.47)pen(glint,x,y);
        if(dy>6 && abs(dx)<(15.5-dy)*.87)pen(abs(dx)<1.5?gold[3]:ink,x,y);
        if(abs(abs(dx)-11)+abs(dy-9)<3)pen(rose,x,y);
    }
    return png(f,size);
}
save(join(assets,'textures/item/witch_rune/idol.png'),seal(64,true));
save(join(assets,'textures/item/witch_kiss/idol.png'),seal(32,false));


// Portable Blockbench 5 project. Bedrock inverts X positions and the first two rotation axes.
function blockbench() {
    let seq=0;
    const id=()=> '0a710000-0220-4013-8000-'+String(++seq).padStart(12,'0');
    const point=([x,y,z])=>round([-x,y,z]);
    const rot=([x,y,z]=zero)=>[-x,-y,z];
    const elements=[], groups=[], outliner=[], byName=new Map(), animations=[];
    const texture={uuid:id(),id:'0',name:'ovation.png',width:256,height:256,uv_width:256,uv_height:256,
        source:'data:image/png;base64,'+Buffer.from(png(frame,256)).toString('base64'),
        internal:true,visible:true,render_mode:'default',render_sides:'auto',use_as_default:true};
    for(const b of bones) {
        const uuid=id(),node={uuid,isOpen:false,children:[]};
        groups.push({name:b.name,uuid,origin:point(b.pivot),rotation:rot(b.rotation),
            visibility:b.name!=='auditorium',export:true,autouv:0,shade:true,locked:false});
        (b.parent?byName.get(b.parent).children:outliner).push(node);
        byName.set(b.name,node);
        for(const c of b.cubes) {
            const [x,y,z]=c.origin,[w,h,d]=c.size;
            const faces={};
            for(const side of ['north','east','south','west','up','down']) {
                const face=c.uv[side];
                if(!face) {faces[side]={texture:null,uv:[0,0,0,0]};continue;}
                const [u,v]=face.uv,[du,dv]=face.uv_size;
                const uv=side==='up'||side==='down'?[u+du,v+dv,u,v]:[u,v,u+du,v+dv];
                faces[side]={uv,texture:0};
            }
            const cubeId=id();
            elements.push({name:b.name+'_'+(node.children.length+1),uuid:cubeId,type:'cube',box_uv:false,
                origin:point(c.pivot||b.pivot),rotation:rot(c.rotation),autouv:0,faces,
                from:round([-x-w,y,z]),to:round([-x,y+h,z+d])});
            node.children.push(cubeId);
        }
    }
    for(const [name,clip] of Object.entries(anim.animations)) {
        const animators={};
        for(const [name,channels] of Object.entries(clip.bones)) {
            const keyframes=[];
            for(const [channel,track] of Object.entries(channels)) {
                for(const [key,vector] of Object.entries(Array.isArray(track)?[track]:track)) {
                    const [x,y,z]=channel==='position'?point(vector):channel==='rotation'?rot(vector):vector;
                    keyframes.push({uuid:id(),channel,time:Number(key),interpolation:'linear',color:-1,
                        data_points:[{x:String(x),y:String(y),z:String(z)}]});
                }
            }
            animators[byName.get(name).uuid]={name,type:'bone',keyframes};
        }
        animations.push({uuid:id(),name,loop:'loop',snapping:20,length:clip.animation_length,animators});
    }
    const project={meta:{format_version:'5.0',model_format:'geckolib_model',box_uv:false},
        name:'ovation',model_identifier:'ovation',visible_box:[6,7,3],resolution:{width:256,height:256},
        elements,groups,outliner,textures:[texture],animations,ai_used:true,ai_agents:'Codex'};
    save(join(root,'model/ovation/ovation.bbmodel'),JSON.stringify(project)+'\n');
}
blockbench();
