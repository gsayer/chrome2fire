const status = document.querySelector('#status')
chrome.runtime.onMessage.addListener(message => {
  if (message.status) status.textContent = message.status
})
for (const button of document.querySelectorAll('button')) {
  button.onclick = async () => {
    const [tab] = await chrome.tabs.query({active:true, currentWindow:true})
    status.textContent = 'Connexion…'
    const result = await chrome.runtime.sendMessage({action:button.id, tabId:tab.id})
    if (result?.error) status.textContent = result.error
  }
}
