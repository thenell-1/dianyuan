(function () {
  function collectDocs(win, out) {
    try {
      if (win && win.document) {
        out.push(win.document);
        var frames = win.document.querySelectorAll('iframe, frame');
        for (var i = 0; i < frames.length; i++) {
          try {
            if (frames[i].contentWindow) collectDocs(frames[i].contentWindow, out);
          } catch (e) {}
        }
      }
    } catch (e) {}
  }

  function parseWeeks(text) {
    var weeks = [];
    if (!text) return weeks;
    var clean = text.replace(/\s+/g, '').replace(/第/g, '');
    var oddOnly = clean.indexOf('单') >= 0;
    var evenOnly = clean.indexOf('双') >= 0;
    var re = /(\d+)(?:\s*[-~至]\s*(\d+))?/g;
    var m;
    while ((m = re.exec(clean)) !== null) {
      var a = parseInt(m[1], 10);
      var b = m[2] ? parseInt(m[2], 10) : a;
      if (a >= 1 && a <= 30 && b >= a && b <= 30) {
        for (var w = a; w <= b; w++) {
          if (oddOnly && w % 2 === 0) continue;
          if (evenOnly && w % 2 === 1) continue;
          if (weeks.indexOf(w) < 0) weeks.push(w);
        }
      }
    }
    weeks.sort(function (x, y) { return x - y; });
    return weeks;
  }

  /** 宽松周次文本："1-16周" "1-16" "第1-16周" "13,14周" "1-16周(单)" "1-16(双周)" */
  var WEEK_RE = /(第?\s*[\d,\-~至]+\s*(?:周(?:\s*\([单双]\))?|\s*\([单双][周]?\)))/;

  /** 从一段文本里抓周次片段（带「周」或「(单)/(双)」才算，避免把 [03-04]节 当周次） */
  function extractWeeksText(raw) {
    if (!raw) return '';
    var m = raw.match(WEEK_RE);
    if (m) return m[1].replace(/\s+/g, '').replace(/^第/, '');
    // 纯数字串但后面带「周」（"13,14周" / "1-16周"，无「第」字）
    var m2 = raw.match(/([\d,\-~至]+周)/);
    if (m2) return m2[1].replace(/\s+/g, '');
    return '';
  }

  function parsePeriodSpan(text, fallbackStart, fallbackEnd) {
    if (text) {
      var m = text.match(/(\d+)\s*[-~至,]\s*(\d+)\s*节/);
      if (m) {
        var s = parseInt(m[1], 10);
        var e = parseInt(m[2], 10);
        if (s >= 1 && e >= s && e <= 16) return [s, e];
      }
      var m2 = text.match(/\[(\d+)(?:-(\d+))?节?\]/);
      if (m2) {
        var s2 = parseInt(m2[1], 10);
        var e2 = m2[2] ? parseInt(m2[2], 10) : s2;
        if (s2 >= 1 && e2 >= s2 && e2 <= 16) return [s2, e2];
      }
    }
    return [fallbackStart, fallbackEnd];
  }

  /** 从节次文本（"3-4节" / "[03-04]节"）里清掉非周次的数字串，避免干扰周次识别 */
  function stripPeriods(text) {
    if (!text) return '';
    return text
      .replace(/\[\d+(?:-\d+)?节?\]/g, '')
      .replace(/\d+\s*[-~至]\s*\d+\s*节/g, '')
      .replace(/\d+\s*节/g, '')
      .replace(/\s+/g, ' ').trim();
  }

  function inferTerm(doc) {
    var now = new Date();
    var y = now.getFullYear();
    var month = now.getMonth() + 1;
    var xnm = month >= 8 ? y : y - 1;
    var term = month >= 8 || month === 1 ? 1 : 2;
    try {
      var text = (doc.body ? doc.body.innerText : '').slice(0, 1200);
      var m = text.match(/(20\d{2})\s*[-–]\s*20\d{2}\s*学年第?\s*([123一二三])\s*学期/);
      if (m) {
        xnm = parseInt(m[1], 10);
        term = m[2] === '2' || m[2] === '二' ? 2 : (m[2] === '3' || m[2] === '三' ? 3 : 1);
      }
    } catch (e) {}
    return { xnm: xnm, term: term };
  }

  /**
   * 从 DOM 节点里把所有叶子节点（font/span/a/u/b/i）的独立 textContent 收集出来作为字段候选。
   * 新版强智 DOM 不再用 innerText + 换行分隔字段，而是每个字段一个 font/span。
   */
  function collectLeafTexts(rootEl) {
    var out = [];
    if (!rootEl) return out;
    var selectors = 'font, span, a, u, b, i, div, label';
    var all = rootEl.querySelectorAll(selectors);
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      // 跳过 wrapper（还有子元素的容器），只取叶子节点
      if (el.querySelector('*')) continue;
      var txt = (el.textContent || '').replace(/\s+/g, ' ').trim();
      if (txt && txt.length >= 1 && txt.length <= 60) out.push(txt);
    }
    // 再加上 rootEl 自身的直接文本（没有子元素的时候）
    if (!rootEl.querySelector('*')) {
      var direct = (rootEl.textContent || '').replace(/\s+/g, ' ').trim();
      if (direct && direct.length >= 1 && direct.length <= 60) out.push(direct);
    }
    return out;
  }

  /** 判断一条文本是否是「字段标签」（新版强智 DOM 里 label 和 value 分 span） */
  function isLabelOnly(text) {
    var t = text.replace(/[:：\s]/g, '');
    return t === '教师' || t === '老师' || t === '地点' || t === '教室' || t === '上课地点'
      || t === '周次' || t === '节次' || t === '学分' || t === '学时' || t === '班级'
      || t === '上课' || t === '备注' || t === '校区' || t === '教学班';
  }

  /**
   * 字段清洗：lines 堆在一起的 innerText / 叶子节点 textContent → 拆成 name/teacher/place/weeksText
   * 不依赖 title 属性（新版强智 title 属性常缺失），纯靠内容关键词分类。
   */
  function parseBlockLines(lines, fallbackStart, fallbackEnd) {
    var weeksText = '', teacher = '', place = '';
    var placeCandidates = [];
    var weekCandidates = [];
    var periodCandidates = [];
    var nameCandidates = [];
    var startP = fallbackStart, endP = fallbackEnd;

    // 第一轮：按特征分类进桶（每条 line 里可能混多种内容，节次/周次先抠出来剥掉，剩余再进后续分支）
    for (var i = 0; i < lines.length; i++) {
      var line = (lines[i] || '').trim();
      if (!line) continue;
      // 跳过纯字段 label（DOM 里 label 和 value 分 span 时的 label 项）
      if (isLabelOnly(line)) continue;

      // 先把节次片段抠走并剥掉（同一行里可能混着周次/课名）
      var periodHit = false;
      var pm = line.match(/(\d+)\s*[-~至,]\s*(\d+)\s*节/);
      if (pm) { startP = parseInt(pm[1], 10); endP = parseInt(pm[2], 10); line = line.replace(/(\d+)\s*[-~至,]\s*(\d+)\s*节/g, ' '); periodHit = true; }
      // pm2 必须区分有节和无节的方括号：有节剥带节的，无节（如[03-04]）也剥
      var pm2b = line.match(/\[(\d+)(?:-(\d+))?\s*节\]/);       // [03-04]节
      var pm2a = line.match(/\[(\d+)(?:-(\d+))?\]/);            // [03-04]（无节）
      var pm2 = pm2b || pm2a;
      if (pm2) {
        startP = parseInt(pm2[1], 10); endP = pm2[2] ? parseInt(pm2[2], 10) : startP;
        line = line.replace(/\[(\d+)(?:-(\d+))?\s*节?\]/g, ' '); periodHit = true;
      }
      var pm3 = line.match(/^(\d+)\s*节$/);
      if (pm3) { startP = parseInt(pm3[1], 10); endP = startP; line = line.replace(/^(\d+)\s*节$/g, ' '); periodHit = true; }
      line = line.replace(/\s+/g, ' ').trim();
      if (periodHit && line.length <= 1) continue; // 剥完节次只剩单字脏词（节/周等）
      if (!line) continue;

      var wt = extractWeeksText(line);
      if (wt) {
        weekCandidates.push(wt);
        // 把周次片段也剥掉，剩余继续进地点/课名分支（混合行场景）
        line = line.replace(/(第?\s*[\d,\-~至]+\s*(?:周(?:\s*\([单双]\))?|\s*\([单双][周]?\)))/g, ' ');
        line = line.replace(/\s+/g, ' ').trim();
        if (!line) continue;
      }

      // 地点判断：含「楼/馆/室/厅/区/场/实训/机房/教室/礼堂」关键词，或数字+字母结构，
      // 或「公共」开头接数字（公共4-804 这种强智格式），或**含数字且不是节次/周次**（课名通常无数字）
      var hasPlaceKeyword = /(楼|馆|室|厅|区|校区|场|实训|机房|教室|礼堂|实验|办公室|教学楼)/.test(line);
      var hasPlaceStruct = /\d+[A-Za-z]/.test(line) && /\d+/.test(line);
      var hasBuildingTag = /公共\s*\d/.test(line) || /软件\s*\d/.test(line) || /教学楼\s*\d/.test(line);
      var hasAnyDigit = /\d/.test(line) && !/[节周]/.test(line);
      if (!/周/.test(line) && (hasPlaceKeyword || hasPlaceStruct || hasBuildingTag || hasAnyDigit)) {
        // placeCandidates 精准提取 location 片段 — 匹配所有 location 关键词+数字组合
        var locRe = /(公共\s*\d[\-0-9A-Za-z]*|(软件|计算机|电气|土木|机械|实验|实训)\s*(?:楼|馆|室)?\d[\-0-9A-Za-z]*|教学楼\s*(?:楼)?\d[\-0-9A-Za-z]*|办公楼\s*(?:楼)?\d[\-0-9A-Za-z]*|\d+\s*(?:楼|馆|室|厅|场|实训|机房|教室|礼堂))/g;
        var locParts = line.match(locRe);
        var cleanPlace = locParts && locParts.length ? locParts.join(' ') : line.replace(/^(地点|教室|上课地点)[:：]?/, '').trim();
        placeCandidates.push(cleanPlace);

        // 关键：混合行场景 — location 和 name 粘一行时，先剥掉 location 片段，把剩余纯中文进 nameCandidates
        var stripped = line
          .replace(/公共\s*\d[\-0-9A-Za-z]*/g, '')    // 公共4-704
          .replace(/(软件|计算机|电气|机械|土木|实验|实训|教学楼|办公楼)\s*\d[\-0-9A-Za-z]*/g, '')
          .replace(/\[\d+(?:-\d+)?\s*节?\]/g, '')      // [03-04]节
          .replace(/\d+(?:-\d+)?\s*节\b/g, '')         // 3-4节
          .replace(/(第?\s*[\d,\-~至]+\s*(?:周(?:\s*\([单双]\))?|\s*\([单双][周]?\)))/g, '')
          .replace(/节/g, '').replace(/\s+/g, ' ').trim();
        if (stripped && stripped.length >= 3 && /[\u4e00-\u9fa5]/.test(stripped) && !/\d/.test(stripped)) {
          nameCandidates.push(stripped);
        }
        continue;
      }

      // 短纯中文（<=12字、无数字、无脏词） → 教师
      if (teacher === '' && line.length <= 12 && !/\d/.test(line) && !/[周节楼馆室厅校区场公共实训]/.test(line)) {
        teacher = line.replace(/^(教师|老师)[:：]?/, '').trim();
        continue;
      }

      // 其他 → 课程名候选
      nameCandidates.push(line);
    }

    if (weekCandidates.length) weeksText = weekCandidates[0];
    // 地点候选挑含数字最多那条（"公共4-804" 比 "公共关系" 更像真地点）
    if (placeCandidates.length) {
      var bestPlace = placeCandidates[0], bestDigit = (bestPlace.match(/\d/g) || []).length;
      for (var i = 1; i < placeCandidates.length; i++) {
        var d = (placeCandidates[i].match(/\d/g) || []).length;
        if (d > bestDigit) { bestDigit = d; bestPlace = placeCandidates[i]; }
      }
      place = bestPlace;
      // 地点 final cleanup：只剥节次片段（必须带节字或方括号），绝不碰 location 本体
      place = place.replace(/\[\d+(?:-\d+)?\s*节?\]/g, '');   // [03-04]节
      place = place.replace(/\d+(?:-\d+)?\s*节\b/g, '');      // 3-4节（必须有节字）
      place = place.replace(/节/g, '');                       // 残留的单个「节」字
      place = place.replace(/\s+/g, ' ').trim();
    }

    // 课程名候选：先过滤掉明显是地点/节次/周次的条目，再在干净候选里挑最长的
    var cleanNameCandidates = [];
    for (var i = 0; i < nameCandidates.length; i++) {
      var c = nameCandidates[i];
      // 纯课名特征：无数字、不含地点关键词、不含节/周
      var looksLikeName = !/\d/.test(c)
        && !/(节|周|楼|馆|室|厅|场|实训|机房|教室|礼堂|公共\s*\d|软件\s*\d|教学楼\s*\d)/.test(c)
        && /[\u4e00-\u9fa5]/.test(c);
      if (looksLikeName) { cleanNameCandidates.push(c); continue; }
      // 次优：含中文、不含 location-tag 数字后缀
      var mild = !/公共\s*\d/.test(c) && !/\d+[A-Za-z]/.test(c) && !/\d[-~]\d/.test(c);
      if (mild) cleanNameCandidates.push(c);
    }
    var name = '';
    if (cleanNameCandidates.length) {
      for (var i = 0; i < cleanNameCandidates.length; i++)
        if (cleanNameCandidates[i].length > name.length) name = cleanNameCandidates[i];
    } else {
      // 实在没有就退回原始候选里挑一个，但必须含中文
      for (var i = 0; i < nameCandidates.length; i++)
        if (/[\u4e00-\u9fa5]/.test(nameCandidates[i]) && nameCandidates[i].length > name.length)
          name = nameCandidates[i];
    }
    name = stripNameDirt(name);

    // 兜底：从已清洗候选池提取（而非原始 dirty lines，避免先命中教师名）
    if (!name) {
      var fallbackPool = cleanNameCandidates.length ? cleanNameCandidates : nameCandidates;
      if (fallbackPool.length) {
        for (var i = 0; i < fallbackPool.length; i++) {
          var fm = fallbackPool[i].match(/[\u4e00-\u9fa5]{3,15}/);
          if (fm) { name = fm[0]; break; }
        }
      }
    }

    // 如果被「地点误判」吃掉了真正的课名 —— 把纯中文且含课名关键词的 place 挪回 name
    // 保护：含数字/楼/馆/室/厅/场/实训/机房的 place 是真地点，绝不挪
    if (place && !/\d/.test(place) && !/(楼|馆|室|厅|场|实训|机房|教室|礼堂|教学楼|办公楼)/.test(place)) {
      // 纯中文 place 且长度合理 → 很可能是被误判的课名（如「公共关系」「思想政治」）
      if (place.length >= 3 && place.length <= 12 && !/(公共\s*\d|公共\d|软件\s*\d)/.test(place)) {
        name = place; place = '';
      }
    }

    return { name: name, teacher: teacher, place: place, weeksText: weeksText, startP: startP, endP: endP };
  }

  /** 脏数据兜底：把 name 里粘进来的周次/节次/地点残片剥掉 */
  function stripNameDirt(name) {
    if (!name) return '';
    var n = name;
    // 前置周次「13-14周」「13,14周」「第13-14周」「第13,14周」
    n = n.replace(/^(第\s*)?\s*[\d,\-~至]+\s*(?:周(?:\s*\([单双]\))?|\s*\([单双][周]?\))\s*/, '');
    // 节次片段
    // 节次片段：必须含「节」字，避免贪婪吃地点里的数字如"公共4-704"
    n = n.replace(/\[?\d+(?:[-~至,]\d+)?\s*节\]?/g, '');
    n = n.replace(/第\s*\d+(?:[-~至,]\d+)?\s*节/g, '');
    // 含数字的地点前缀（"公共4-804" / "公共4" / "软件301" / "教学楼A301"）
    n = n.replace(/公共\s*\d[\-0-9A-Za-z]*/g, '');
    n = n.replace(/(软件|计算机|电气|机械|土木|实验|实训|教学楼|办公楼)\s*\d[\-0-9A-Za-z]*/g, '');
    // 兜底剥掉残留的「公共+数字」
    n = n.replace(/公共\s*\d+/g, '');
    n = n.replace(/\s+/g, ' ').trim();
    // 如果剥完还是含脏特征，只保留开头纯中文名词（最可能是课名）
    if (/\d+[-~至]\d+/.test(n) || /节|周|楼|馆|室|厅|场|实训|机房/.test(n)) {
      var m = n.match(/^[\u4e00-\u9fa5]{3,18}/);
      if (m) n = m[0];
    }
    return n;
  }

  // 1) 正方新教务 (ZFSoft / jwglxt)
  function tryZFSoft(doc) {
    var grid = doc.querySelector('#kbgrid_table_0, table.timetable, table[id*="kbgrid"]');
    if (!grid) return null;
    var items = [];
    var tds = grid.querySelectorAll('td[id]');
    for (var i = 0; i < tds.length; i++) {
      var td = tds[i];
      var idMatch = td.id.match(/^(\d+)-(\d+)$/);
      if (!idMatch) continue;
      var day = parseInt(idMatch[1], 10);
      var startP = parseInt(idMatch[2], 10);
      if (day < 1 || day > 7 || startP < 1 || startP > 16) continue;
      var blocks = td.querySelectorAll('.timetable_con');
      for (var j = 0; j < blocks.length; j++) {
        var b = blocks[j];
        var rawLines = (b.innerText || '').split(/\r?\n/).map(function (s) { return s.trim(); }).filter(Boolean);
        if (!rawLines.length) continue;
        var parsed = parseBlockLines(rawLines, startP, Math.min(14, startP + 1));
        if (!parsed.name) continue;
        var weeks = parseWeeks(parsed.weeksText);
        // 对 ZFSoft 也检查 DOM title 属性（如果还在就优先用）
        var titleEl = b.querySelector('.title, span.title, u');
        if (titleEl && !parsed.name) parsed.name = titleEl.innerText.trim();
        items.push({
          name: parsed.name,
          dayOfWeek: day,
          startPeriod: parsed.startP,
          endPeriod: parsed.endP,
          weeks: weeks.length ? weeks : [1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16],
          weeksText: weeks.length ? parsed.weeksText : '',
          weeksEstimated: !weeks.length,
          place: parsed.place,
          teacher: parsed.teacher,
        });
      }
    }
    return items.length ? items : null;
  }

  // 2) 强智教务 (QZ / jsxsd) — 针对真实 DOM 结构精准解析
  // 真实结构：
  //   <div class="kbcontent">
  //     新媒体运营技术<br>                    ← 课名（纯文本，第一个 font 之前）
  //     <font title="老师">谢济江</font><br>  ← 教师
  //     ----------------<br>                  ← 分界线（5+破折号）
  //     <font title="周次(节次)">3-9,11-12,16-18周</font><br>
  //     <font title="教室">信息交通1-610-...[01-02]节</font><br>  ← 教室+节次粘一起
  //   </div>
  function tryQZ(doc) {
    var table = doc.querySelector('#kbtable, #timetable, table[id*="kbtable"]');
    if (!table) return null;
    var items = [];
    var rows = table.querySelectorAll('tr');
    for (var r = 1; r < rows.length; r++) {
      var cells = rows[r].querySelectorAll('td');
      if (cells.length < 5) continue;
      for (var c = 0; c < cells.length && c < 7; c++) {
        var td = cells[c];
        var dayOfWeek = c + 1; // 星期一=1
        // 节次：强智 kbtable 每个大节占一行，一行 = 2 小节
        // r=1 → 第一大节(1-2节)，r=2 → 第二大节(3-4节)，r=5 → 第五大节(9-10节)
        // ⚠️ 千万不要用 hidden input 的 GUID 后缀当节次！格式是 GUID-{星期}-{大节内小节}，
        //    例：周一格子 = GUID-1-1/GUID-1-2，周三 = GUID-3-1/GUID-3-2，跟节次无关
        var startP = (r - 1) * 2 + 1;
        var endP = startP + 1;

        // 用 kbcontent div（显示版，不是 hidden 的 kbcontent1）
        var kbDiv = td.querySelector('.kbcontent');
        if (!kbDiv) continue;
        var blockText = (kbDiv.innerText || '').trim();
        if (!blockText || blockText === '&nbsp;') continue;

        // ===== 按「-----」分节，每节独立解析成一条课程记录 =====
        // 真实 DOM：一个 kbcontent 格子里挤多段课程，段间分隔是 21 个连字符；
        // 而 teacher 与周次之间是 16 个连字符 —— 所以必须用 18+ 才能只在段边界切分
        // 每段结构都完整：课名(文本节点) → <br> → <font title="老师"> → ----(16个-) → <font title="周次(节次)"> → <font title="教室">
        // ⚠️ 不能只取第一节：实测周三5-6节格子里有 6 段（AIGC 14周/前端1周/AIGC 15周/数据分析 16-18周）
        var chunks = kbDiv.innerHTML.split(/-{18,}/);
        for (var k = 0; k < chunks.length; k++) {
          var tmp = doc.createElement('div');
          tmp.innerHTML = chunks[k].trim();
          if (!tmp.innerText || !tmp.innerText.trim()) continue;

          var name = '', teacher = '', place = '', weeksText = '';

          // 课名：该分节里第一个 font[title] 之前的第一个非空文本节点
          // 真实 DOM 结构：TEXT("课名") → BR → FONT[title="老师"]
          var firstFont = tmp.querySelector('font[title]');
          if (firstFont && firstFont.parentNode) {
            for (var pn = firstFont.parentNode.firstChild; pn; pn = pn.nextSibling) {
              if (pn === firstFont) break;
              if (pn.nodeType === 3) { // Text node
                var txt = pn.textContent.trim();
                if (txt && txt.length >= 2) {
                  // 保留课名里的 [ ] （ ) 等（如 体育III[智信篮球3班]），只剥末尾标点
                  name = txt.replace(/[^\u4e00-\u9fa5A-Za-z0-9（）()\[\] ]+$/, '').trim();
                  break;
                }
              }
            }
          }

          // 教师：font[title="老师"]
          var teacherEl = tmp.querySelector('font[title="老师"], font[title="教师"], font[title*="老师"], font[title*="教师"]');
          if (teacherEl) teacher = teacherEl.textContent.trim();

          // 周次：font[title*="周次"]，剥掉括号里的节次片段
          var weekEl = tmp.querySelector('font[title*="周次"]');
          if (weekEl) {
            weeksText = weekEl.textContent.trim();
            weeksText = weeksText.replace(/[\(\[](\d+)\s*[-~至,]\s*(\d+)\s*节?[\)\]]/g, '').trim();
            weeksText = weeksText.replace(/\(周\)/g, '周').trim();
          }

          // 教室：font[title="教室"]，末尾剥掉粘的节次 [01-02]节
          var roomEl = tmp.querySelector('font[title="教室"], font[title="地点"], font[title*="教室"], font[title*="地点"]');
          if (roomEl) {
            var rawPlace = roomEl.textContent.trim();
            place = rawPlace.replace(/\[(\d+)(?:-(\d+))?\]?\s*节?$/, '').trim();
          }

          // ===== 如果 DOM title 提取失败 → fallback 到 parseBlockLines =====
          if (!name) {
            var fallbackLines = (tmp.innerText || '').split(/\r?\n/).map(function (s) { return s.trim(); }).filter(Boolean);
            var parsed = parseBlockLines(fallbackLines, startP, endP);
            if (parsed.name) name = parsed.name;
            if (!teacher && parsed.teacher) teacher = parsed.teacher;
            if (!place && parsed.place) place = parsed.place;
            if (!weeksText && parsed.weeksText) weeksText = parsed.weeksText;
          }

          if (!name || name === '&nbsp;') continue;

          var weeksEstimated = false;
          var weeks = parseWeeks(weeksText);
          if (!weeks.length) {
            weeks = [1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16];
            weeksText = '';
            weeksEstimated = true;
          }

          items.push({
            name: name,
            dayOfWeek: dayOfWeek,
            startPeriod: startP,
            endPeriod: endP,
            weeks: weeks,
            weeksText: weeksText,
            weeksEstimated: weeksEstimated,
            place: place,
            teacher: teacher,
          });
        }
      }
    }
    return items.length ? items : null;
  }

  // 3) 通用表格启发式解析 (URP / 青果 / 树维 / 其它教务) — 共享 parseBlockLines
  function tryGenericTable(doc) {
    var tables = doc.querySelectorAll('table');
    for (var t = 0; t < tables.length; t++) {
      var table = tables[t];
      var rows = table.querySelectorAll('tr');
      if (rows.length < 4) continue;
      var headerCells = rows[0].querySelectorAll('th, td');
      var dayCols = {};
      var dayNames = ['一', '二', '三', '四', '五', '六', '日'];
      for (var h = 0; h < headerCells.length; h++) {
        var ht = (headerCells[h].innerText || '').trim();
        for (var d = 0; d < 7; d++) {
          if (ht.indexOf('星期' + dayNames[d]) >= 0 || ht.indexOf('周' + dayNames[d]) >= 0) {
            dayCols[h] = d + 1;
          }
        }
      }
      if (Object.keys(dayCols).length < 5) continue;
      var items = [];
      for (var r = 1; r < rows.length; r++) {
        var cells = rows[r].querySelectorAll('td, th');
        var rowLabel = cells[0] ? (cells[0].innerText || '') : '';
        var pm = rowLabel.match(/(\d+)/);
        var baseStart = pm ? parseInt(pm[1], 10) : r;
        for (var c = 0; c < cells.length; c++) {
          var day = dayCols[c];
          if (!day) continue;
          var raw = (cells[c].innerText || '').trim();
          if (!raw || raw.length < 2) continue;
          var rowSpan = parseInt(cells[c].getAttribute('rowspan') || '1', 10);
          var endP = Math.min(16, baseStart + Math.max(1, rowSpan) - 1);
          var parts = raw.split(/\n{2,}|-{4,}/);
          for (var p = 0; p < parts.length; p++) {
            var lines = parts[p].split(/\r?\n/).map(function (s) { return s.trim(); }).filter(Boolean);
            if (!lines.length) continue;
            var parsed = parseBlockLines(lines, baseStart, endP);
            if (!parsed.name) continue;
            var weeks = parseWeeks(parsed.weeksText);
            items.push({
              name: parsed.name,
              dayOfWeek: day,
              startPeriod: parsed.startP,
              endPeriod: parsed.endP,
              weeks: weeks.length ? weeks : [1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16],
              weeksText: weeks.length ? parsed.weeksText : '',
              weeksEstimated: !weeks.length,
              place: parsed.place,
              teacher: parsed.teacher,
            });
          }
        }
      }
      if (items.length) return items;
    }
    return null;
  }

  // 入口：安全 try-catch 包裹整个提取流程
  try {
  var docs = [];
  collectDocs(window, docs);
  var found = null;
  var sourceDoc = document;
  for (var i = 0; i < docs.length; i++) {
    found = tryZFSoft(docs[i]) || tryQZ(docs[i]) || tryGenericTable(docs[i]);
    if (found && found.length) { sourceDoc = docs[i]; break; }
  }

  if (!found || !found.length) return JSON.stringify({ status: 'login' });

  var termInfo = inferTerm(sourceDoc);
  var maxWeek = 16;
  var dedup = [];
  var seen = {};
  for (var x = 0; x < found.length; x++) {
    var it = found[x];
    for (var w = 0; w < it.weeks.length; w++) if (it.weeks[w] > maxWeek) maxWeek = it.weeks[w];
    var weeksStr = it.weeks.join(',');
    var rawText = String(it.weeksText || '');
    var parity = rawText.indexOf('单') >= 0 ? 1 : (rawText.indexOf('双') >= 0 ? 2 : 0);
    if (!it.name || !weeksStr) continue;
    var entry = {
      name: String(it.name).slice(0, 80),
      teacher: String(it.teacher || '').slice(0, 40),
      room: String(it.place || '').slice(0, 40),
      day: it.dayOfWeek,
      startNode: it.startPeriod,
      endNode: it.endPeriod,
      weeks: weeksStr,
      parity: parity,
      weeksEstimated: !!it.weeksEstimated
    };
    // 去重：同课名 + 同节次 + 同星期 + 同起始周 视为同一门课；重复时优先保留非估算周次
    var key = [entry.name, entry.day, entry.startNode, entry.endNode, entry.weeks, entry.room].join('|');
    if (!seen[key]) { seen[key] = dedup.length; dedup.push(entry); }
    else if (dedup[seen[key]].weeksEstimated && !entry.weeksEstimated) { dedup[seen[key]] = entry; }
  }

  return JSON.stringify({
    status: 'ready',
    sourceUrl: (function () { try { return sourceDoc.location.href; } catch (e) { return ''; } })(),
    semester: termInfo.xnm + '-' + (termInfo.xnm + 1) + '-' + termInfo.term,
    maxWeek: Math.min(25, Math.max(16, maxWeek)),
    remarks: '',
    courses: dedup.slice(0, 300)
  });
  } catch (e) {
    return JSON.stringify({ status: 'error', message: String(e && e.message || e).substring(0, 200) });
  }
})();
