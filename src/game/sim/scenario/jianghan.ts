import { createEmptyMap, hexKey } from '../hex';
import { emptyPool } from '../stats';
import type {
  City,
  Faction,
  Officer,
  PersonDef,
  TroopPool,
  WorldState,
} from '../types';

function person(
  id: string,
  name: string,
  lead: number,
  war: number,
  intel: number,
  pol: number,
  cha: number,
  specialty: PersonDef['specialty'] = 'none',
): PersonDef {
  return {
    id,
    name,
    stats: { lead, war, intel, pol, cha },
    ambition: 50,
    aptitudes: {
      cavalry: 'A',
      infantry: 'A',
      spear: 'A',
      archer: 'A',
    },
    specialty,
  };
}

function basePool(): TroopPool {
  const p = emptyPool();
  p.infantry = 4000;
  p.spear = 2500;
  p.cavalry = 1500;
  p.archer = 1500;
  p.siege = 500;
  return p;
}

export function createJianghanCampaign(playerFaction = 'liu'): WorldState {
  const map = createEmptyMap(14, 10);
  // Paint terrain
  const hills = ['3,2', '4,2', '8,1', '9,2', '10,3', '2,6', '11,7'];
  const forests = ['5,3', '6,4', '7,5', '4,5', '9,5', '3,7'];
  const wetlands = ['6,6', '7,6', '8,6'];
  for (const k of hills) map.hexes[k] = 'hill';
  for (const k of forests) map.hexes[k] = 'forest';
  for (const k of wetlands) map.hexes[k] = 'wetland';
  for (let q = 0; q < 14; q++) map.hexes[hexKey({ q, r: 4 })] = 'water';
  // roads along middle band
  for (let q = 1; q < 13; q++) {
    map.edges.push({
      a: { q, r: 3 },
      b: { q: q + 1, r: 3 },
      kind: 'road',
    });
  }
  // river ferries / bridges
  map.edges.push(
    { a: { q: 4, r: 3 }, b: { q: 4, r: 5 }, kind: 'bridge' },
    { a: { q: 7, r: 3 }, b: { q: 7, r: 5 }, kind: 'ferry' },
    { a: { q: 10, r: 3 }, b: { q: 10, r: 5 }, kind: 'bridge' },
  );

  const factions: Faction[] = [
    {
      id: 'cao',
      name: '宛北军',
      color: '#6b3a2a',
      personality: 'aggressive',
      isPlayer: playerFaction === 'cao',
    },
    {
      id: 'liu',
      name: '汉水盟',
      color: '#1f5c45',
      personality: 'steady',
      isPlayer: playerFaction === 'liu',
    },
    {
      id: 'sun',
      name: '江东营',
      color: '#2a4a7a',
      personality: 'aggressive',
      isPlayer: playerFaction === 'sun',
    },
  ];

  const city = (
    id: string,
    name: string,
    q: number,
    r: number,
    factionId: string,
  ): City => {
    map.hexes[hexKey({ q, r })] = 'city';
    return {
      id,
      name,
      hex: { q, r },
      factionId,
      tier: 'prefecture',
      population: 100000,
      agri: 70,
      commerce: 60,
      loyalty: 80,
      gold: 3000,
      food: 6000,
      wall: 1000,
      wallMax: 1000,
      training: 70,
      morale: 70,
      pool: basePool(),
      engines: { ram: 0, tower: 0, catapult: 0 },
      governorId: null,
      workshop: false,
    };
  };

  const cities: City[] = [
    city('wan', '宛城', 2, 2, 'cao'),
    city('xinye', '新野', 5, 2, 'cao'),
    city('xiangyang', '襄阳', 6, 3, 'liu'),
    city('jiangling', '江陵', 5, 6, 'liu'),
    city('jiangxia', '江夏', 9, 5, 'sun'),
    city('chaisang', '柴桑', 11, 6, 'sun'),
  ];

  const people: Record<string, PersonDef> = {};
  const add = (p: PersonDef) => {
    people[p.id] = p;
  };
  // Cao
  add(person('p_caoren', '曹仁', 88, 82, 70, 65, 60, 'defender'));
  add(person('p_xiahoudun', '夏侯惇', 85, 90, 55, 50, 58, 'none'));
  add(person('p_xunyu', '荀彧', 55, 30, 95, 92, 80, 'schemer'));
  add(person('p_yujin', '于禁', 80, 78, 62, 58, 55));
  add(person('p_manchong', '满宠', 70, 55, 82, 78, 60));
  // Liu
  add(person('p_guanyu', '关羽', 92, 96, 75, 60, 85, 'none'));
  add(person('p_zhaoyun', '赵云', 90, 94, 72, 58, 80, 'marcher'));
  add(person('p_zhugeliang', '诸葛亮', 70, 40, 100, 88, 90, 'schemer'));
  add(person('p_zhangfei', '张飞', 84, 98, 45, 40, 55));
  add(person('p_mizhu', '糜竺', 40, 25, 60, 85, 75, 'merchant'));
  // Sun
  add(person('p_zhouyu', '周瑜', 86, 70, 96, 80, 88, 'schemer'));
  add(person('p_ganing', '甘宁', 82, 90, 60, 45, 62, 'marcher'));
  add(person('p_lusu', '鲁肃', 65, 40, 88, 90, 85, 'merchant'));
  add(person('p_taishici', '太史慈', 85, 92, 58, 48, 70));
  add(person('p_huanggai', '黄盖', 80, 86, 70, 55, 68, 'farmer'));

  // Extra fillers for 10 each
  for (const [fid, names] of [
    ['cao', ['李典', '乐进', '徐晃', '典韦', '曹洪']],
    ['liu', ['简雍', '孙乾', '伊籍', '魏延', '黄忠']],
    ['sun', ['程普', '黄盖旧部', '韩当', '蒋钦', '周泰']],
  ] as const) {
    names.forEach((name, i) => {
      add(
        person(
          `p_${fid}_${i}`,
          name,
          70 + i,
          68 + i,
          60 + i,
          55 + i,
          55 + i,
        ),
      );
    });
  }

  const officers: Officer[] = [];
  const place = (
    personId: string,
    factionId: string,
    cityId: string,
    role: Officer['role'],
  ) => {
    const id = `o_${personId}`;
    officers.push({
      id,
      personId,
      factionId,
      cityId,
      armyId: null,
      role,
      capturedBy: null,
    });
    return id;
  };

  const caoGov1 = place('p_caoren', 'cao', 'wan', 'governor');
  place('p_xiahoudun', 'cao', 'wan', 'idle');
  place('p_xunyu', 'cao', 'xinye', 'governor');
  place('p_yujin', 'cao', 'xinye', 'idle');
  place('p_manchong', 'cao', 'wan', 'idle');
  for (let i = 0; i < 5; i++) place(`p_cao_${i}`, 'cao', i < 3 ? 'wan' : 'xinye', 'idle');

  const liuGov1 = place('p_guanyu', 'liu', 'xiangyang', 'governor');
  place('p_zhaoyun', 'liu', 'xiangyang', 'idle');
  place('p_zhugeliang', 'liu', 'jiangling', 'governor');
  place('p_zhangfei', 'liu', 'jiangling', 'idle');
  place('p_mizhu', 'liu', 'xiangyang', 'idle');
  for (let i = 0; i < 5; i++)
    place(`p_liu_${i}`, 'liu', i < 3 ? 'xiangyang' : 'jiangling', 'idle');

  place('p_zhouyu', 'sun', 'jiangxia', 'governor');
  place('p_ganing', 'sun', 'jiangxia', 'idle');
  place('p_lusu', 'sun', 'chaisang', 'governor');
  place('p_taishici', 'sun', 'chaisang', 'idle');
  place('p_huanggai', 'sun', 'jiangxia', 'idle');
  for (let i = 0; i < 5; i++)
    place(`p_sun_${i}`, 'sun', i < 3 ? 'jiangxia' : 'chaisang', 'idle');

  cities.find((c) => c.id === 'wan')!.governorId = caoGov1;
  cities.find((c) => c.id === 'xiangyang')!.governorId = liuGov1;
  cities.find((c) => c.id === 'xinye')!.governorId = officers.find(
    (o) => o.personId === 'p_xunyu',
  )!.id;
  cities.find((c) => c.id === 'jiangling')!.governorId = officers.find(
    (o) => o.personId === 'p_zhugeliang',
  )!.id;
  cities.find((c) => c.id === 'jiangxia')!.governorId = officers.find(
    (o) => o.personId === 'p_zhouyu',
  )!.id;
  cities.find((c) => c.id === 'chaisang')!.governorId = officers.find(
    (o) => o.personId === 'p_lusu',
  )!.id;

  return {
    seed: 671,
    decade: 1,
    dayInDecade: 0,
    year: 1,
    month: 1,
    season: 'spring',
    weather: 'clear',
    phase: 'planning',
    map,
    factions,
    cities,
    officers,
    people,
    armies: [],
    sites: [],
    events: [
      {
        day: 0,
        decade: 1,
        text: '江汉争衡开启。三方各据两城，在大地图上布阵交锋。',
        kind: 'system',
      },
    ],
    winnerId: null,
    result: 'ongoing',
  };
}
