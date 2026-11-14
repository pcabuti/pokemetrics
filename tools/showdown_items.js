// Saca de Pokémon Showdown (paquete npm "pokemon-showdown") los objetos que
// existen en una generación y lo que hacen con el daño (el código de sus
// funciones, para que build_data.py compruebe lo curado en ITEM_POWER), lo que
// dan a Lanzamiento (Fling) y a Don Natural (Natural Gift), y el tipo de
// las tablas, las gemas y los discos. Una generación por proceso.
//   uso: npm i pokemon-showdown && for g in 2 3 4 5; do
//          node tools/showdown_items.js $g > <carpeta>/sd_items_$g.json; done
const {Dex}=require('pokemon-showdown');
const g=+process.argv[2];
const D=Dex.mod('gen'+g);
const POWER=['onBasePower','onModifyAtk','onModifySpA','onModifyDamage','onModifyDamagePhase2'];
const out=[];
for (const it of D.items.all()){
  if (it.isNonstandard || it.gen>g || it.num<=0) continue;
  const e={id:it.id, name:it.name, num:it.num};
  if (it.isPokeball) e.ball=true;
  if (it.isBerry) e.berry=true;
  if (it.isGem) e.gem=it.name.replace(/ Gem$/,'').toLowerCase();
  if (it.onPlate) e.plate=it.onPlate.toLowerCase();
  if (it.onDrive) e.drive=it.onDrive.toLowerCase();
  if (it.fling && g>=4) e.fling=it.fling.basePower;
  if (it.naturalGift && g>=4) e.ng=[it.naturalGift.basePower, it.naturalGift.type.toLowerCase()];
  if (it.itemUser) e.user=it.itemUser;
  const h={};
  for (const k of POWER) if (it[k]) h[k]=String(it[k]).replace(/\s+/g,' ');
  if (it.condition) for (const k of POWER) if (it.condition[k]) h['condition.'+k]=String(it.condition[k]).replace(/\s+/g,' ');
  if (Object.keys(h).length) e.h=h;
  out.push(e);
}
console.log(JSON.stringify(out));
