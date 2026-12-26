const status = document.querySelector('#status')
const settings = document.querySelector('#settings')
const address = document.querySelector('#address')
const code = document.querySelector('#code')
address.value = localStorage.getItem('address') || ''
settings.open = !localStorage.getItem('key')
address.onchange = () => {
  if (address.value.trim() !== localStorage.getItem('address')) localStorage.removeItem('key')
  localStorage.setItem('address', address.value.trim())
}
function show(message) {
  status.textContent = message
  if (!localStorage.getItem('key')) settings.open = true
}
const fullHD = document.querySelector('#fullHD')
fullHD.checked = localStorage.getItem('fullHD') === 'true'
fullHD.onchange = () => localStorage.setItem('fullHD', String(fullHD.checked))
chrome.runtime.sendMessage({target:'status'}).then(message => {
  if (message?.status) show(message.status)
}).catch(() => {})
chrome.runtime.onMessage.addListener(message => {
  if (message.status) show(message.status)
})
for (const button of document.querySelectorAll('button')) {
  button.onclick = async () => {
    if (button.id !== 'stop') {
      address.onchange()
      if (!address.value.trim() || (!localStorage.getItem('key') && !/^\d{6}$/.test(code.value))) {
        return show('Ouvre Chrome2Fire sur la télé et saisis son adresse et son code.')
      }
      if (code.value) localStorage.setItem('code', code.value)
    }
    const [tab] = await chrome.tabs.query({active:true, currentWindow:true})
    status.textContent = 'Connexion…'
    const result = await chrome.runtime.sendMessage({action:button.id, tabId:tab.id})
    if (result?.error || result?.status) show(result.error || result.status)
  }
}
