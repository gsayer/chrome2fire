chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({id:'tab', title:'Caster l’onglet sur Fire TV', contexts:['page','video']})
})
async function cast(action, tabId) {
  if (action === 'stop') {
    await chrome.offscreen.closeDocument().catch(() => {})
    return {status:'Diffusion arrêtée.'}
  }
  if (action !== 'tab') throw Error('Action inconnue.')
  await chrome.offscreen.closeDocument().catch(() => {})
  await chrome.offscreen.createDocument({
    url:'offscreen.html', reasons:['USER_MEDIA','WEB_RTC'],
    justification:'Diffuser l’onglet sélectionné vers la Fire TV.'
  })
  const streamId = await chrome.tabCapture.getMediaStreamId({targetTabId: tabId})
  return chrome.runtime.sendMessage({target:'offscreen', streamId})
}
chrome.runtime.onMessage.addListener((message, sender, respond) => {
  if (!message.action) return
  cast(message.action, message.tabId).then(respond, error => respond({error:error.message}))
  return true
})
chrome.contextMenus.onClicked.addListener((info, tab) => {
  cast(info.menuItemId, tab.id).catch(error => {
    chrome.action.setTitle({title:error.message})
    chrome.action.setBadgeText({text:'!'})
  })
})
