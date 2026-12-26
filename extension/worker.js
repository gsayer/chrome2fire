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
  const result = await chrome.runtime.sendMessage({target:'offscreen', streamId})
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

chrome.commands.onCommand.addListener((command, tab) => {
  if (command === 'toggle-cast') requestCast('toggle', tab?.id)
})

chrome.contextMenus.onClicked.addListener((info, tab) => {
  if (info.menuItemId === 'tab') requestCast('tab', tab.id)
})
