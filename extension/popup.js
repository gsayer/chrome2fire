const status = document.querySelector('#status')
chrome.runtime.sendMessage({target:'status'}).then(message => {
  if (message?.status) status.textContent = message.status
}).catch(() => {})
chrome.runtime.onMessage.addListener(message => {
  if (message.status) status.textContent = message.status
})
for (const button of document.querySelectorAll('button')) {
  button.onclick = async () => {
    const [tab] = await chrome.tabs.query({active:true, currentWindow:true})
    status.textContent = 'Connexion…'
    const fullHD = document.querySelector('#fullHD').checked
    const result = await chrome.runtime.sendMessage({action:button.id, tabId:tab.id, fullHD})
    if (result?.error || result?.status) status.textContent = result.error || result.status
  }
}
