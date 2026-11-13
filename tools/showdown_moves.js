// Saca de Pokémon Showdown (paquete npm "pokemon-showdown") los datos de
// combate de cada movimiento en una generación: tipo, categoría, potencia,
// precisión, PP, prioridad, objetivo, efecto secundario y características.
// Una generación por proceso (así cada una sale limpia).
//   uso: npm i pokemon-showdown && for g in 1 2 3 4 5; do
//          node tools/showdown_moves.js $g > <carpeta>/sd_moves_$g.json; done
// build_data.py los cruza con PokeAPI (ver MOVE_FIX allí).
const {Dex}=require('pokemon-showdown');
const g=+process.argv[2];
const D=Dex.mod('gen'+g), CUR=Dex.mod('gen9');
const out={};
for (const m of D.moves.all()){
  if (m.isNonstandard && m.isNonstandard!=='Past' && m.isNonstandard!=='Unobtainable') continue;
  if (m.num<=0 || m.num>559 || m.gen>g || m.isZ || m.isMax) continue;
  if (m.num===237 && m.name!=='Hidden Power') continue;  // Poder Oculto de cada tipo: solo el general
  const c=CUR.moves.get(m.id);
  const sec=m.secondary?[m.secondary]:(m.secondaries||[]);
  const e={id:m.id, type:m.type, cat:m.category, bp:m.basePower, acc:m.accuracy, pp:m.pp, pri:m.priority, target:m.target,
    flags:Object.keys(m.flags).filter(k=>m.flags[k]).sort(),
    chance:sec.length?Math.max(...sec.map(s=>s.chance||100)):null};
  if (m.critRatio && m.critRatio>1) e.crit=m.critRatio;
  if (m.multihit) e.multihit=m.multihit;
  if (m.drain) e.drain=m.drain;
  if (m.recoil) e.recoil=m.recoil;
  if (m.ohko) e.ohko=true;
  if (m.damage) e.damage=m.damage;
  if (m.selfdestruct) e.selfdestruct=m.selfdestruct;
  if (m.willCrit) e.willCrit=true;
  if (m.ignoreImmunity) e.ii=true;
  // Cómo funciona, en inglés, en esta generación (Showdown elige el texto de cada una; MIT).
  e.desc=m.desc||m.shortDesc;
  // Efectos (para los filtros): estados, cambios de stats, clima, campo, cambios de Pokémon...
  const fx={};
  const add=(k,v)=>{ (fx[k]=fx[k]||[]).push(v); };
  if (m.status) add('status', m.status);
  if (m.volatileStatus) add('volatile', m.volatileStatus);
  if (m.boosts) add('boosts', m.target==='self'||m.target==='allySide'||m.target==='allies'||m.target==='adjacentAllyOrSelf' ? {self:m.boosts} : {target:m.boosts});
  if (m.self && m.self.boosts) add('boosts', {self:m.self.boosts});
  if (m.self && m.self.volatileStatus) add('selfVolatile', m.self.volatileStatus);
  if (m.selfBoost && m.selfBoost.boosts) add('boosts', {self:m.selfBoost.boosts});
  for (const s of sec){
    if (s.status) add('status', s.status);
    if (s.volatileStatus) add('volatile', s.volatileStatus);
    if (s.boosts) add('boosts', {target:s.boosts});
    if (s.self && s.self.boosts) add('boosts', {self:s.self.boosts});
  }
  for (const k of ['weather','sideCondition','pseudoWeather','slotCondition','selfSwitch','forceSwitch','stallingMove','heal','sleepUsable','breaksProtect','ignoreDefensive','ignoreEvasion','thawsTarget'])
    if (m[k]) fx[k]=m[k];
  if (m.basePowerCallback) fx.bpCallback=true;
  if (m.onBasePower) fx.onBasePower=true;
  if (m.damageCallback) fx.damageCallback=true;
  if (m.onModifyType) fx.modifyType=true;
  if (Object.keys(fx).length) e.fx=fx;
  // ¿Lo fija la generación (mods de Showdown) o viene heredado de los datos de hoy?
  e.own={};
  for (const [k,a,b] of [['type',m.type,c.type],['bp',m.basePower,c.basePower],['acc',m.accuracy,c.accuracy],
      ['pp',m.pp,c.pp],['pri',m.priority,c.priority],['target',m.target,c.target],['cat',m.category,c.category]])
    if (a!==b) e.own[k]=true;
  out[m.num]=e;
}
process.stdout.write(JSON.stringify(out));
