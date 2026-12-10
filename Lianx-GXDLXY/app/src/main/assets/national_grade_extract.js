// 强智 / 正方 / URP 等教务系统「成绩查询页」表格启发式提取。
// 输出：JSON.stringify({ status, rows, parsed, dropped, items: [...] })
//   status  : 'ready' 解析出成绩 | 'empty' 识别到成绩表但一条都没解析成功 | 'login' 连成绩表都没找到
//   rows    : 扫描到的候选数据行数（表头识别成功且列数足够的 tr）
//   parsed  : 成功映射成成绩条目的行数
//   dropped : 候选行里被丢弃的行数（缺课名 / 缺成绩 / 汇总行等）
//   items   : [{ course, rawScore, credits, gpa, type, regular, finalExam, semester }]
// 未检测到成绩表时输出 { status: 'login' }，交由上层提示用户登录并进入成绩页。
(function () {
  function collectDocs(win, out) {
    try {
      if (win && win.document) {
        out.push(win.document);
        var frames = win.document.querySelectorAll('iframe, frame');
        for (var i = 0; i < frames.length; i++) {
          try { if (frames[i].contentWindow) collectDocs(frames[i].contentWindow, out); } catch (e) {}
        }
      }
    } catch (e) {}
  }

  // 从文本里识别形如 2025-2026-1 或 2025-2026学年第1学期
  function detectSemester(text) {
    if (!text) return '';
    var m = text.match(/(20\d{2})\s*[-–—]\s*20\d{2}\s*[-–—]\s*([1-3])/);
    if (m) return m[1] + '-' + (parseInt(m[1], 10) + 1) + '-' + m[2];
    var m2 = text.match(/(20\d{2})\s*[-–—]\s*20\d{2}\s*学年\s*第?\s*([一二1-3])\s*学期/);
    if (m2) {
      var t = (m2[2] === '二' || m2[2] === '2') ? 2 : ((m2[2] === '三' || m2[2] === '3') ? 3 : 1);
      return m2[1] + '-' + (parseInt(m2[1], 10) + 1) + '-' + t;
    }
    return '';
  }

  function inferDefaultSemester() {
    var now = new Date();
    var y = now.getFullYear();
    var month = now.getMonth() + 1;
    var xnm = month >= 8 ? y : y - 1;
    var term = (month >= 8 || month === 1) ? 1 : 2;
    return xnm + '-' + (xnm + 1) + '-' + term;
  }

  function findColIndex(headerTexts, keywords, excludes) {
    for (var i = 0; i < headerTexts.length; i++) {
      var h = headerTexts[i];
      if (excludes && excludes.length) {
        var blocked = false;
        for (var e = 0; e < excludes.length; e++) {
          if (h.indexOf(excludes[e]) >= 0) { blocked = true; break; }
        }
        if (blocked) continue;
      }
      for (var k = 0; k < keywords.length; k++) {
        if (h.indexOf(keywords[k]) >= 0) return i;
      }
    }
    return -1;
  }

  // 去掉课程名前的课程代码，如 “6666GB21 Linux操作系统应用” → “Linux操作系统应用”
  function cleanCourseName(raw) {
    if (!raw) return '';
    var s = String(raw).replace(/\s+/g, ' ').trim();
    s = s.replace(/^[A-Za-z0-9][A-Za-z0-9_\-]{4,23}[\s:：\-—]+(?=[\u4e00-\u9fa5A-Za-z])/, '');
    return s.trim();
  }

  function cellText(cells, idx) {
    if (idx < 0 || idx >= cells.length) return '';
    return (cells[idx].innerText || '').replace(/\s+/g, ' ').trim();
  }

  /**
   * 在单个 document 里找成绩表。
   * 返回 { items, rows, parsed, dropped } —— 只要找到了成绩表头就返回（即使 items 为空，
   * 也要把诊断数字带回去，上层才能区分「没找到表」和「找到表但一行都没解析成功」）。
   * 返回 null 表示这个 document 里连成绩表头都没识别到。
   */
  function tryExtract(doc) {
    var tables = doc.querySelectorAll('table');
    var pageText = doc.body ? (doc.body.innerText || '') : '';
    var pageSemester = detectSemester(pageText) || inferDefaultSemester();
    // 首个「识别到成绩表但没解析出条目」的结果，作为兜底诊断返回
    var fallback = null;

    for (var t = 0; t < tables.length; t++) {
      var rows = tables[t].querySelectorAll('tr');
      if (rows.length < 2) continue;

      var headerRow = -1;
      var nameCol = -1, scoreCol = -1, creditCol = -1, gpaCol = -1;
      var typeCol = -1, regCol = -1, finalCol = -1, semCol = -1;

      // 在前 4 行内寻找表头：含「课程」且含「成绩/学分/绩点」之一
      for (var r = 0; r < Math.min(rows.length, 4); r++) {
        var cells = rows[r].querySelectorAll('th, td');
        var texts = [];
        for (var ci = 0; ci < cells.length; ci++) {
          texts.push((cells[ci].innerText || '').replace(/\s+/g, '').trim());
        }
        var joined = texts.join('|');
        if (joined.indexOf('课程') < 0) continue;
        if (joined.indexOf('成绩') < 0 && joined.indexOf('学分') < 0 && joined.indexOf('绩点') < 0) continue;

        // 课程名优先取「课程名称/课程名」列，避免误把「课程代码」当课名
        nameCol = findColIndex(texts, ['课程名称', '课程名']);
        if (nameCol < 0) {
          nameCol = findColIndex(texts, ['课程'], ['课程代码', '课程编号', '课程号', '代码', '编号', '序号', '门数', '性质', '类别', '类型']);
        }
        if (nameCol < 0) nameCol = findColIndex(texts, ['课程'], null);
        scoreCol = findColIndex(texts, ['总评成绩', '最终成绩', '总评', '成绩', '分数']);
        creditCol = findColIndex(texts, ['学分']);
        gpaCol = findColIndex(texts, ['绩点', 'gpa', 'GPA']);
        typeCol = findColIndex(texts, ['课程性质', '课程类别', '课程类型', '类别', '性质']);
        regCol = findColIndex(texts, ['平时成绩', '平时分', '平时']);
        finalCol = findColIndex(texts, ['期末成绩', '考试成绩', '期末', '考试']);
        semCol = findColIndex(texts, ['学年学期', '学期']);

        if (nameCol >= 0 && (scoreCol >= 0 || creditCol >= 0)) { headerRow = r; break; }
      }
      if (headerRow < 0) continue;

      var maxIdx = Math.max(nameCol, scoreCol, creditCol, gpaCol, typeCol, regCol, finalCol, semCol);
      var items = [];
      var candidateRows = 0;
      for (var r2 = headerRow + 1; r2 < rows.length; r2++) {
        var c2 = rows[r2].querySelectorAll('td');
        if (c2.length <= maxIdx) continue;
        candidateRows++;
        var course = cleanCourseName(cellText(c2, nameCol));
        if (!course) continue;
        // 若课程名单元格只剩代码（无中文），从同一行其他列找中文课程名兜底
        if (!/[\u4e00-\u9fa5]/.test(course)) {
          var alt = '';
          for (var k = 0; k < c2.length; k++) {
            if (k === nameCol || k === scoreCol || k === creditCol || k === gpaCol ||
                k === semCol || k === typeCol || k === regCol || k === finalCol) continue;
            var t = cellText(c2, k);
            if (!t || !/[\u4e00-\u9fa5]/.test(t) || /^\d+(\.\d+)?$/.test(t)) continue;
            if (t.length > alt.length) alt = t;
          }
          if (alt) course = cleanCourseName(alt);
        }
        // 过滤汇总行/空行
        if (course === '合计' || course === '总计' || course === '平均') continue;
        var rawScore = cellText(c2, scoreCol);
        if (!rawScore) continue;
        var rawSemester = cellText(c2, semCol);
        var semester = rawSemester ? (detectSemester(rawSemester) || pageSemester) : pageSemester;
        items.push({
          course: course.slice(0, 100),
          rawScore: rawScore.slice(0, 20),
          credits: cellText(c2, creditCol),
          gpa: cellText(c2, gpaCol),
          type: cellText(c2, typeCol),
          regular: cellText(c2, regCol),
          finalExam: cellText(c2, finalCol),
          semester: semester,
        });
      }
      if (items.length) {
        return { items: items, rows: candidateRows, parsed: items.length, dropped: candidateRows - items.length };
      }
      // 有表头却没有条目：记下诊断数字，继续找下一个 table
      if (!fallback) {
        fallback = { items: [], rows: candidateRows, parsed: 0, dropped: candidateRows };
      }
    }
    return fallback;
  }

  var docs = [];
  collectDocs(window, docs);
  var found = null;      // 解析出的成绩条目
  var statsHit = null;   // 命中成绩表的诊断数字（优先取有结果的，其次取首个找到表头的）
  for (var i = 0; i < docs.length; i++) {
    var hit = tryExtract(docs[i]);
    if (!hit) continue;
    if (hit.items.length) { found = hit.items; statsHit = hit; break; }
    if (!statsHit) statsHit = hit;
  }

  var rows = statsHit ? statsHit.rows : 0;
  var parsed = statsHit ? statsHit.parsed : 0;
  var dropped = statsHit ? statsHit.dropped : 0;

  if (!found || !found.length) {
    // rows > 0 → 表头找到了但一行都没解析成功（列格式不支持）；否则连表都没找到（没进成绩页/登录失效）
    return JSON.stringify({
      status: rows > 0 ? 'empty' : 'login',
      rows: rows,
      parsed: parsed,
      dropped: dropped,
    });
  }
  return JSON.stringify({
    status: 'ready',
    rows: rows,
    parsed: parsed,
    dropped: dropped,
    items: found.slice(0, 500),
  });
})();
