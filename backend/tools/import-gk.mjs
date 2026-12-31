// Run from the repository root with Node 20+. Only the statutory text is indexed.
import { readFile, mkdir, writeFile } from 'node:fs/promises'
import { setTimeout as pause } from 'node:timers/promises'

const required = ('779 780 781 782 783 702 708 709 711 717 720 721 723 724 725 730 ' +
  '309 310 314 328 330 333 380 381 381.1 393 395 401 421 422 424 428 431 432 450 450.1 452 453 ' +
  '671 672 673 674 675 676 677 678 679 680 681 682 683 684 685 686 687 688 ' +
  '454 455 456 457 458 459 460 469 470 475 476 477 485 486 487 488 489 491 492 497 503 506 516 518 523 ' +
  '549 550 551 554 555 556 557 558 606 607 609 610 611 612 614 615 616 617 619 620 621 622 623 ' +
  '15 160 161 165.1 168 196 199 200 307 307.1 313 317 319 329 331 394 400 406.1 410 416 417 420 423 425 429 431.2 434 438 451 807 808 809 810 811 1102').split(' ')
const cache = 'backend/target/gk'
await mkdir(cache, {recursive:true})
const origin = 'https://legalacts.ru'
const plain = html => html.replace(/<[^>]+>/g,'').replaceAll('&quot;','"').replaceAll('&nbsp;',' ')
  .replaceAll('&lt;','<').replaceAll('&gt;','>').replaceAll('&amp;','&').replace(/\s+/g,' ').trim()

async function fetchPage(path, key) {
  const local = cache+'/'+key+'.html'
  if (process.argv.includes('--resume')) {
    try { return await readFile(local,'utf8') } catch (e) { if (e.code !== 'ENOENT') throw e }
  }
  for (let attempt=0; ; attempt++) {
    await pause(450 + 1500*attempt)
    try {
      const response = await fetch(origin+path, {signal:AbortSignal.timeout(16000), redirect:'error'})
      if (!response.ok) throw new Error('HTTP '+response.status+' '+path)
      const html = await response.text()
      if (!html.includes('Гражданский кодекс Российской Федерации')) throw new Error('Unexpected page '+path)
      await writeFile(local,html)
      return html
    } catch (e) {
      if (attempt>=3 || e.message.startsWith('HTTP 4')) throw e
    }
  }
}

const toc = new Map()
for (const part of [1,2]) {
  const html = await fetchPage('/kodeks/GK-RF-chast-'+part+'/', 'index-'+part)
  const edition = plain(html.match(/<h1[^>]*>([\s\S]+?)<\/h1>/)[1]).match(/\(ред\. от [^)]+\)/)[0]
  for (const [,path,number,title] of html.matchAll(/<a href="(\/kodeks\/GK-RF-chast-\d\/[a-z0-9./-]+\/statja-[\d.]+\/)">Статья ([\d.]+)\. ([^<]+)<\/a>/g)) {
    if (path.endsWith('/statja-'+number+'/')) toc.set(number,{part,number,title:plain(title),edition,path})
  }
}
const missing=required.filter(n=>!toc.has(n))
if (missing.length) throw new Error('Missing articles '+missing)
const articles = []
for (const number of required) {
  const {path,...meta} = toc.get(number)
  const html = await fetchPage(path,number)
  const heading = plain(html.match(/<h1[^>]*>([\s\S]+?)<\/h1>/)[1])
  if (heading!=='Статья '+number+'. '+meta.title || !html.includes(meta.edition)) throw new Error('Review '+number+' '+heading)
  const body = html.split('<div class="main-center-block-article-text">')[1].split('<div')[0]
  const paragraphs = [...body.matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/g)].map(m=>plain(m[1])).filter(Boolean)
  if (!paragraphs.length || paragraphs.some(t=>/КонсультантПлюс|Судебная практика|<\/|&\w+;/.test(t))) throw new Error('Review paragraphs '+number)
  articles.push({...meta,url:origin+path,text:paragraphs.join('\n')})
  if (articles.length%10===0) console.log(articles.length,'/',required.length)
}
const snapshot={retrievedOn:new Date().toISOString().slice(0,10),articles}
await writeFile('backend/target/gk-candidate.json',JSON.stringify(snapshot,null,2)+'\n')
console.log('Review backend/target/gk-candidate.json before replacing the packaged snapshot.')
