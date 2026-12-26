chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.create({id:'video', title:'Caster la vidéo sur Fire TV', contexts:['video']})
  chrome.contextMenus.create({id:'tab', title:'Caster l’onglet sur Fire TV', contexts:['page','video']})
})
async function cast(action, tabId, url, fullHD = false) {
  if (action === 'stop') {
    await chrome.offscreen.closeDocument().catch(() => {})
    return {status:'Diffusion arrêtée.'}
  }
  if (action === 'video' && !url) {
    const [page] = await chrome.scripting.executeScript({
      target:{tabId},
      func:() => {
        const videos = Array.from(document.querySelectorAll('video'))
        return (videos.find(v => !v.paused) || videos[0])?.currentSrc || location.href
      }
    })
    url = page.result
  }
  if (action === 'video' && !/^https:\/\/[^?#]+\.mp4(?:[?#]|$)/i.test(url))
    throw Error('Vidéo directe indisponible. Choisis « Caster l’onglet ».')
  await chrome.offscreen.closeDocument().catch(() => {})
  await chrome.offscreen.createDocument({
    url:'offscreen.html', reasons:['USER_MEDIA','WEB_RTC'],
    justification:'Diffuser l’onglet sélectionné vers la Fire TV.'
  })
  const streamId = action === 'tab' ? await chrome.tabCapture.getMediaStreamId({targetTabId: tabId}) : null
  return chrome.runtime.sendMessage({target:'offscreen', streamId, url, fullHD})
}
chrome.runtime.onMessage.addListener((message, sender, respond) => {
  if (!message.action) return
  cast(message.action, message.tabId, null, message.fullHD).then(respond, error => respond({error:error.message}))
  return true
})
chrome.contextMenus.onClicked.addListener((info, tab) => {
  cast(info.menuItemId, tab.id, info.srcUrl).catch(error => {
    chrome.action.setTitle({title:error.message})
    chrome.action.setBadgeText({text:'!'})
  })
})
