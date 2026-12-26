chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({id:'tab', title:'Caster l’onglet sur Fire TV', contexts:['page','video']})
})
function setBadge(text, title = 'Caster sur Fire TV') {
  chrome.action.setBadgeBackgroundColor({color:text === '!' ? '#a62949' : '#17714e'})
  chrome.action.setBadgeText({text})
  chrome.action.setTitle({title})
}

async function cast(action, tabId) {
  const open = await chrome.offscreen.hasDocument()
  if (action === 'toggle') {
    const state = open && await chrome.runtime.sendMessage({target:'status'})
    action = state?.casting ? 'stop' : 'tab'
  }
  if (open) await chrome.offscreen.closeDocument()
  if (action === 'stop') {
    setBadge('')
    return {status:'Diffusion arrêtée.'}
  }
  if (!tabId) throw Error('Sélectionne un onglet à partager.')
  setBadge('…', 'Connexion à la Fire TV…')
  await chrome.offscreen.createDocument({
    url:'offscreen.html', reasons:['USER_MEDIA','WEB_RTC'],
    justification:'Diffuser l’onglet sélectionné vers la Fire TV.'
  })
  const streamId = await chrome.tabCapture.getMediaStreamId({targetTabId: tabId})
  const result = await chrome.runtime.sendMessage({target:'offscreen', streamId, tabId})
  if (result?.error) throw Error(result.error)
  return result
}

// Keep rapid shortcut presses and popup actions in order.
let pending = Promise.resolve()
function requestCast(action, tabId) {
  pending = pending.then(() => cast(action, tabId)).catch(error => {
    setBadge('!', error.message)
    return {error:error.message}
  })
  return pending
}

chrome.runtime.onMessage.addListener((message, sender, respond) => {
  if (sender.url === chrome.runtime.getURL('offscreen.html') && message.target === 'player') {
    chrome.scripting.executeScript({
      target:{tabId:message.tabId}, func:controlPlayer, args:[message.command]
    }).then(([frame]) => respond(frame?.result), () => respond(null))
    return true
  }
  if (sender.url === chrome.runtime.getURL('offscreen.html') && message.status) {
    let text = ''
    if (message.casting) text = message.connected ? '✓' : '…'
    else if (message.error) text = '!'
    setBadge(text, text ? message.status : undefined)
    return
  }
  if (!['tab', 'stop'].includes(message.action)) return
  requestCast(message.action, message.tabId).then(respond)
  return true
})

// Runs in the captured tab's isolated world. Only normalized geometry leaves the page.
async function controlPlayer(command) {
  let best
  function visit(root, offsetX, offsetY) {
    for (const element of root.querySelectorAll('video, iframe')) {
      const box = element.getBoundingClientRect()
      if (box.width < 80 || box.height < 45 || getComputedStyle(element).visibility === 'hidden') continue
      const x = box.x + offsetX
      const y = box.y + offsetY
      if (element.localName === 'iframe') {
        if (element.contentDocument) visit(element.contentDocument, x + element.clientLeft, y + element.clientTop)
        continue
      }
      if (!element.videoWidth || element.ended) continue
      const area = box.width * box.height
      const playing = !element.paused
      if (!best || (playing && !best.playing) || (playing === best.playing && area > best.area)) {
        best = {element, playing, area, x, y, width:box.width, height:box.height}
      }
    }
  }
  visit(document, 0, 0)
  if (!best) return null
  const {element:video, x, y, width, height} = best
  if (command === 'pause' || (command === 'toggle' && !video.paused)) video.pause()
  else if (command === 'play' || command === 'toggle') await video.play()
  else if (command === 'forward' || command === 'back') {
    if (!video.seekable.length) return null
    const time = video.currentTime + (command === 'forward' ? 10 : -10)
    video.currentTime = Math.max(video.seekable.start(0), Math.min(time, video.seekable.end(video.seekable.length - 1)))
  }
  if (x < -1 || y < -1 || x + width > innerWidth + 1 || y + height > innerHeight + 1) return {}
  return {rect:[x / innerWidth, y / innerHeight, width / innerWidth, height / innerHeight,
    innerWidth / innerHeight].map(value => Math.round(Math.max(0, value) * 10000))}
}

chrome.commands.onCommand.addListener((command, tab) => {
  if (command === 'toggle-cast') requestCast('toggle', tab?.id)
})

chrome.contextMenus.onClicked.addListener((info, tab) => {
  if (info.menuItemId === 'tab') requestCast('tab', tab.id)
})
