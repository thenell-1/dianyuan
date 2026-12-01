/**
 * 综测计算核心逻辑 —— 自 demo《综测计算器.html》(C:\Users\123\Desktop) 的
 * <script id="calc-core"> 逐字移植（方案 Q13：逻辑与数据处理方式原样保留，仅简化 UI 与操作）。
 * UI 胶水层（DOM 渲染/懒加载等）未移植。
 */

/* eslint-disable */
// ============ 默认参数 ============
export const DEF: any = {
  name:"", klass:"智信2501", year:"2025-2026",
  moral:{b1:40,b2:20,b3:20,add:0,sub:0},
  courses:[],
  acaMode:"arith",
  // 专业排名（选填，只用于台账/申报材料，不参与计算）
  rankNo:"", rankTotal:"",
  // 德育分项（懒加载面板填；填了就自动汇总到 add/sub）
  moralItems:{ bonus:{}, deduct:{} },
  // 处分与一票否决（【综测】第五条、细则二）
  punish:"none",   // none / warn / serious / demerit
  // 处分口径（第五条）：true＝按原文「不得评优秀、良好」，最高合格
  //                   false＝按「降一级」执行（优秀→良好、良好→合格）
  punishStrict:true,
  veto:false,      // 一票否决情形
  duty:false,      // 担任学生干部满一学期（优干必要条件，评优条件文件明列）
  dev:{a:0,b:0,c:0},
  w:{moral:30,aca:40,dev:30,a:60,b:20,c:20},
  devMult:10, devCap:100, devCapOn:true,
  line:{exc:85,good:70,pass:60,moral:80,fail:60,pe:80,
        qySingle:90,qyAvg:92, shSingle:80,shAvg:85, gbSingle:80,gbAvg:82},
  // 4+2 学分：前 4 类各至少 1 学分，后 3 类合计至少 2 学分，总 6 学分毕业
  // 名称与「到梦空间」界面一致
  e42:{思想成长:0, 工作实践:0, 志愿公益:0, 文体活动:0,
       创新创业:0, 职业技能:0, 其他类别:0},
  // 本学年二课学分（按类别录入，汇总后写入 dev.a，计入综测）
  // 与 e42 区别：e42 是三年累计（核对毕业），e42Year 只算本学年（算综测）
  e42Year:{思想成长:0, 工作实践:0, 志愿公益:0, 文体活动:0,
           创新创业:0, 职业技能:0, 其他类别:0},
  e42Req:{单类:1, 后三类合计:2, 总学分:6},
  veteran:false,      // 退伍复学（第十四条）
  e42Grade:""         // 年级：一年级/二年级/三年级，用于6月进度核查
};

// 4+2 的四个必选类（到梦空间名称；文体活动=制度「文艺体育」）
export const E42_FIRST4: string[] = ["思想成长","工作实践","志愿公益","文体活动"];
// 后三类（其他类别=制度「其他」）
export const E42_LAST3: string[] = ["创新创业","职业技能","其他类别"];

// ============ 配置项 vs 数据项 ============
// 配置项：权重、等级线、评优门槛、封顶、处分口径 —— 重置时保留用户改过的值
// 数据项：学生信息、课程、德育分、发展分、二课学分、处分/否决/任职等 —— 重置时清空
export const CFG_KEYS = ["w","line","devMult","devCap","devCapOn","punishStrict","e42Req"];
// 数据项（这些键在重置时回到 DEF 的默认值）
export const DATA_KEYS = [
  "name","klass","year","courses","moral","moralItems","dev","acaMode",
  "rankNo","rankTotal","punish","veto","duty","veteran","e42Grade","e42","e42Year"
];

// 只重置数据，保留配置
export function resetData(cur: any){
  const cp = (o: any) => JSON.parse(JSON.stringify(o));   // 自带深拷贝，不依赖外部
  const cfg: any = {};
  CFG_KEYS.forEach((k: any)=>{ cfg[k] = cp(cur[k]); });
  const next = cp(DEF);
  CFG_KEYS.forEach((k: any)=>{ next[k] = cfg[k]; });
  next.klass = "";          // 班级也算数据，清空
  return next;
}


export function num(v: any, d?: any){ const n=parseFloat(v); return Number.isFinite(n)?n:(d===undefined?0:d); }

// ============ 计算 ============
export function calc(st: any){
  // 德育
  const mb = num(st.moral.b1)+num(st.moral.b2)+num(st.moral.b3);
  const moral = clamp(mb + num(st.moral.add) - num(st.moral.sub), 0, 100);
  const moralOK = moral >= num(st.line.moral);
  // 一票否决：基础分不得分（【综测】细则二）
  const vetoed = !!st.veto;

  // 智育
  const rows = (st.courses||[]).filter((c: any) => c && c.score!=="" && c.score!=null && c.score!==undefined);
  let sum=0, cr=0, wsum=0, fail=0;
  let minS: number | null = null;
  rows.forEach((c: any)=>{
    const s=num(c.score), k=num(c.credit);
    sum+=s; cr+=k; wsum+=s*k;
    if(minS===null||s<minS) minS=s;
    if(s<num(st.line.fail,60)) fail++;
  });
  const arith = rows.length ? sum/rows.length : 0;
  const weight = cr>0 ? wsum/cr : 0;
  const aca = st.acaMode==="weight" ? weight : arith;
  const minV = minS===null?0:minS;

  // 发展
  const A = num(st.dev.a) * num(st.devMult);
  const B = num(st.dev.b);
  const C = num(st.dev.c);
  const devRaw = A*(num(st.w.a)/100) + B*(num(st.w.b)/100) + C*(num(st.w.c)/100);
  const dev = st.devCapOn ? Math.min(num(st.devCap), devRaw) : devRaw;

  // 总分
  const total = moral*(num(st.w.moral)/100) + aca*(num(st.w.aca)/100) + dev*(num(st.w.dev)/100);

  // 等级（含处分与一票否决限制）
  // 【综测】第五条：受警告/严重警告 → 不得评定优秀、良好；受记过及以上 → 原则上定为不合格
  // 【综测】细则二：一票否决情形 → 基础分不得分，综测一票否决
  let grade: any, gradeNote="";
  if(vetoed){
    grade="不达标";
    gradeNote="一票否决";
  }else if(!moralOK){
    grade="不达标";
    gradeNote="德育<"+fn(st.line.moral);
  }else{
    if(total>=num(st.line.exc)) grade="优秀";
    else if(total>=num(st.line.good)) grade="良好";
    else if(total>=num(st.line.pass)) grade="合格";
    else grade="不合格";
    // 处分影响（第五条）
    // 原文：「受警告、严重警告处分的，不得评定为优秀、良好」→ 最高只能到「合格」
    // 若本院实际按「降一级」执行，把 punishStrict 关掉（参数面板可切）
    const pn = st.punish || "none";
    if(pn==="demerit"){
      grade="不合格"; gradeNote="记过及以上";
    }else if(pn==="serious" || pn==="warn"){
      const nm = pn==="warn" ? "警告" : "严重警告";
      if(st.punishStrict !== false){
        if(grade==="优秀" || grade==="良好"){ grade="合格"; gradeNote=nm+"·封顶合格"; }
        else gradeNote = nm;
      }else{
        if(grade==="优秀"){ grade="良好"; gradeNote=nm+"·降级"; }
        else if(grade==="良好"){ grade="合格"; gradeNote=nm+"·降级"; }
        else gradeNote = nm;
      }
    }
  }

  return {mb,moral,moralOK,vetoed,rows,sum,cr,wsum,arith,weight,aca,minV,fail,
          A,B,C,devRaw,dev,total,grade,gradeNote};
}

// ============ 4+2 学分核对 ============
// 规则（【二课】桂电职院〔2025〕213号 第十四条）：
//   前 4 类（思想成长/工作实践/志愿公益/文艺体育）各至少 1 学分
//   后 3 类（创新创业/职业技能/其他）合计至少 2 学分
//   总计 6 学分方可毕业；各项目不设上限
//
// 分类名以「到梦空间」显示为准（与制度叫法不同，已标注）：
//   到梦空间「文体活动」 = 制度「文艺体育」
//   到梦空间「其他类别」 = 制度「其他」
export function calcE42(st: any){
  const e = st.e42 || {};
  const req = Object.assign({单类:1,后三类合计:2,总学分:6}, st.e42Req||{});

  // 退伍复学：凭退役证明直接赋予 4+2 学分（第十四条末句）
  if(st.veteran){
    return {first4: E42_FIRST4.map(k=>({k,v:1,ok:true})),
            last3: E42_LAST3.map((k:any)=>({k,v:0})),
            last3Sum: 2, total: 6, lastOK: true, totalOK: true,
            allOK: true, miss: [] as string[], veteran: true};
  }

  const first4 = E42_FIRST4.map(k => ({ k, v:num(e[k]), ok:num(e[k]) >= num(req.单类) }));
  const last3  = E42_LAST3.map(k => ({ k, v:num(e[k]) }));
  const last3Sum = last3.reduce((a,x)=>a+x.v, 0);
  const total = first4.reduce((a,x)=>a+x.v, 0) + last3Sum;
  const lastOK = last3Sum >= num(req.后三类合计);
  const totalOK = total >= num(req.总学分);
  const allOK = first4.every(x=>x.ok) && lastOK && totalOK;
  const miss: string[] = [];
  first4.forEach(x=>{ if(!x.ok) miss.push(x.k+" 还差 "+fn(num(req.单类)-x.v)+" 学分"); });
  if(!lastOK) miss.push("后三类合计还差 "+fn(num(req.后三类合计)-last3Sum)+" 学分");
  if(!totalOK) miss.push("总学分还差 "+fn(num(req.总学分)-total)+" 学分");
  return {first4, last3, last3Sum, total, lastOK, totalOK, allOK, miss, veteran:false};
}

// 本学年二课学分合计（发展素质 A 项的来源）
// 与 calcE42 的区别：只算本学年，不做 4+2 判定
export function sumE42Year(st: any){
  const e = st.e42Year || {};
  return E42_FIRST4.concat(E42_LAST3).reduce((a,k)=>a+num(e[k]), 0);
}

// 年级进度核查（第十七条）：
//   每年6月核查一、二年级；原则上一年级不少于3学分、二年级不少于6学分
export function checkGradeProgress(total: any, grade: any){
  if(!grade) return null;
  if(grade==="一年级"){
    const need = 3;
    return {grade, need, ok: total>=need, diff: Math.max(0, need-total),
            text: total>=need ? "一年级要求≥3学分，已达标"
                              : "一年级要求≥3学分，还差 "+fn(need-total)};
  }
  if(grade==="二年级"){
    const need = 6;
    return {grade, need, ok: total>=need, diff: Math.max(0, need-total),
            text: total>=need ? "二年级要求≥6学分，已达标"
                              : "二年级要求≥6学分，还差 "+fn(need-total)+"（三年级需查漏补缺）"};
  }
  return null;   // 三年级无硬性进度线
}

export function clamp(v:any,a:any,b:any){ return Math.max(a, Math.min(b,v)); }
export function f2(v:any){ return num(v).toFixed(2); }
export function fn(v:any){ const x=num(v); return Number.isInteger(x)?String(x):String(Math.round(x*100)/100); }

// 供自动化测试取用（浏览器中无害）
try{ if(typeof globalThis!=="undefined") (globalThis as any).__ZC__ = { DEF, calc, calcE42, checkGradeProgress, sumE42Year, num, f2, fn }; }catch(e){}
