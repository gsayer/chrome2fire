const $ = id => document.getElementById(id)
const address = $('address')
const code = $('code')
const fullHD = $('fullHD')
const bookmark = $('bookmark')
let current
let removed
let favorites = []
try {
  const saved = JSON.parse(localStorage.getItem('favorites') || '[]')
  if (Array.isArray(saved)) favorites = saved.filter(item => {
    try { return ['http:', 'https:'].includes(new URL(item.url).protocol) }
    catch { return false }
  })
} catch {
  $('status').textContent = 'Impossible de lire les favoris.'
}

function showDevice(open) {
  $('settings').setAttribute('aria-expanded', String(open))
  $('device').hidden = !open
}
address.value = localStorage.getItem('address') || ''
showDevice(!localStorage.getItem('key'))
$('settings').onclick = () => {
  selectView('current')
  showDevice($('device').hidden)
}
address.onchange = () => {
  if (address.value.trim() !== localStorage.getItem('address')) localStorage.removeItem('key')
  localStorage.setItem('address', address.value.trim())
}
fullHD.value = String(localStorage.getItem('fullHD') === 'true')
fullHD.onchange = () => localStorage.setItem('fullHD', fullHD.value)

chrome.commands.getAll().then(commands => {
  const command = commands.find(item => item.name === 'toggle-cast')
  $('shortcut').textContent = command?.shortcut || 'Non attribué'
})
for (const id of ['fullscreen', 'remote', 'adaptive', 'wake']) {
  const control = $(id)
  control.checked = (localStorage.getItem(id) ?? String(id !== 'fullscreen')) === 'true'
  control.onchange = () => localStorage.setItem(id, control.checked)
}

const views = {current:'castView', saved:'savedView', options:'optionsView'}
function selectView(selected) {
  for (const [view, button] of Object.entries(views)) {
    $(button).setAttribute('aria-pressed', String(view === selected))
    $(view).hidden = view !== selected
  }
  if (selected === 'saved') renderFavorites()
}
for (const [view, button] of Object.entries(views)) {
  $(button).onclick = () => selectView(view)
}

function renderFavorites() {
  const selected = favorites.some(item => item.url === current?.url)
  bookmark.textContent = selected ? '★' : '☆'
  bookmark.title = selected ? 'Retirer des favoris' : 'Ajouter aux favoris'
  bookmark.setAttribute('aria-pressed', String(selected))
  bookmark.setAttribute('aria-label', bookmark.title)
  $('count').textContent = favorites.length || ''
  $('undo').hidden = !removed
  $('search').hidden = !favorites.length
  const filter = $('search').value.trim().toLocaleLowerCase()
  const results = favorites.filter(item =>
    (item.title + ' ' + item.url).toLocaleLowerCase().includes(filter))
  $('list').replaceChildren()
  $('empty').textContent = !favorites.length
    ? 'Clique sur ☆ dans Diffusion pour enregistrer la page actuelle.'
    : results.length ? '' : 'Aucun favori trouvé.'
  for (const item of results) {
    const row = document.createElement('li')
    const open = document.createElement('button')
    open.className = 'info'
    open.title = item.url
    const name = document.createElement('strong')
    name.textContent = item.title
    const domain = document.createElement('small')
    domain.textContent = new URL(item.url).hostname
    open.append(name, domain)
    open.onclick = () => chrome.tabs.create({url:item.url})
    const remove = document.createElement('button')
    remove.className = 'remove'
    remove.textContent = '×'
    remove.title = 'Retirer ' + item.title
    remove.setAttribute('aria-label', remove.title)
    remove.onclick = () => toggleFavorite(item)
    row.append(open, remove)
    $('list').append(row)
  }
}

function toggleFavorite(item) {
  const index = favorites.findIndex(entry => entry.url === item.url)
  removed = index < 0 ? null : {item:favorites[index], index}
  if (removed) favorites.splice(index, 1)
  else favorites.unshift(item)
  if (!favorites.length) $('search').value = ''
  localStorage.setItem('favorites', JSON.stringify(favorites))
  renderFavorites()
}
$('undo').onclick = () => {
  favorites.splice(removed.index, 0, removed.item)
  removed = null
  localStorage.setItem('favorites', JSON.stringify(favorites))
  renderFavorites()
}
$('search').oninput = renderFavorites
bookmark.disabled = true
chrome.tabs.query({active:true, currentWindow:true}).then(([tab]) => {
  if (tab && /^https?:\/\//i.test(tab.url)) {
    const domain = new URL(tab.url).hostname
    current = {url:tab.url, title:tab.title || domain}
    $('title').textContent = current.title
    $('title').title = current.title
    $('domain').textContent = domain
    bookmark.disabled = false
    bookmark.onclick = () => toggleFavorite(current)
  } else {
    $('title').textContent = 'Ouvre une page web dans Chrome'
    $('tab').disabled = true
  }
  renderFavorites()
})

function show(message, casting = false) {
  $('status').textContent = message
  $('actions').hidden = casting
  $('stop').hidden = !casting
  if (casting) showDevice(false)
  else if (!localStorage.getItem('key')) showDevice(true)
}
chrome.runtime.sendMessage({target:'status'}).then(message => {
  if (message?.status) show(message.status, message.casting)
}).catch(() => {})
chrome.runtime.onMessage.addListener(message => {
  if (message.status) show(message.status, message.casting)
})
for (const id of ['tab', 'stop']) {
  $(id).onclick = async () => {
    if (id !== 'stop') {
      address.onchange()
      if (!address.value.trim() || (!localStorage.getItem('key') && !/^\d{6}$/.test(code.value))) {
        return show('Saisis l’adresse et le code affichés sur la télé.')
      }
      if (code.value) localStorage.setItem('code', code.value)
    }
    const [tab] = await chrome.tabs.query({active:true, currentWindow:true})
    show('Connexion…', id !== 'stop')
    try {
      const result = await chrome.runtime.sendMessage({action:id, tabId:tab.id})
      if (result?.error) show(result.error)
      else if (result?.status) show(result.status, id !== 'stop')
    } catch {
      show('Rouvre Chrome2Fire et réessaie.')
    }
  }
}
