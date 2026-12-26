let stream, peer, ws, timer, launch, framingTimer
let current = {}
let casting = false
let connected = false

function update(status, error = false) {
  current = {status, casting, connected, error}
  chrome.runtime.sendMessage(current).catch(() => {})
}

function disconnect() {
  clearTimeout(timer)
  clearInterval(framingTimer)
  connected = false
  peer?.close()
  peer = null
  const socket = ws
  ws = null
  socket?.close()
}

function stop(error) {
  casting = false
  launch?.abort()
  disconnect()
  stream?.getTracks().forEach(track => track.stop())
  update(error || 'Diffusion arrêtée.', Boolean(error))
}

async function start({streamId, tabId}) {
  if (!streamId) throw Error('Sélectionne un onglet à partager.')
  const address = localStorage.getItem('address')
  const code = localStorage.getItem('code')
  let credential = code || localStorage.getItem('key')
  localStorage.removeItem('code')
  if (!address || !credential) throw Error('Associe ta Fire TV depuis le menu Chrome2Fire.')
  if (!/^(?:192\.168\.|10\.|172\.(?:1[6-9]|2\d|3[01])\.)[0-9.]+$/.test(address)) {
    throw Error('Vérifie l’adresse affichée sur la télé.')
  }
  const fullHD = localStorage.getItem('fullHD') === 'true'
  const adaptive = localStorage.getItem('adaptive') !== 'false'
  const remote = localStorage.getItem('remote') !== 'false'
  const wake = localStorage.getItem('wake') !== 'false'
  let fullscreen = localStorage.getItem('fullscreen') === 'true'
  const source = {mandatory:{chromeMediaSource:'tab', chromeMediaSourceId:streamId}}
  stream = await navigator.mediaDevices.getUserMedia({video:source, audio:source})
  stream.getVideoTracks()[0].onended = () => stop()
  casting = true
  update('Connexion…')
  let canLaunch = !code
  let deadline = 0

  async function retry(socket) {
    if (socket !== ws) return
    disconnect()
    if (canLaunch) {
      canLaunch = false
      update('Ouverture de Chrome2Fire sur la télé…')
      launch = new AbortController()
      const result = await launchFireTV(address, credential, launch.signal, wake).catch(() => false)
      if (result === 'sleeping') return stop('Réveille la Fire Stick puis réessaie.')
      if (!casting) return
    }
    deadline ||= Date.now() + 12000
    update('Reconnexion à la Fire TV…')
    timer = setTimeout(connect, 1000)
  }

  function connect() {
    if (deadline && Date.now() >= deadline) {
      return stop('Vérifie le Wi-Fi et ouvre Chrome2Fire sur la télé, puis réessaie.')
    }
    const socket = ws = new WebSocket('ws://' + address + ':8789')
    let lastRect = ''
    let measuring = false
    async function player(command, manual = false) {
      if (command === 'measure' && measuring) return
      if (command === 'measure') measuring = true
      const result = await chrome.runtime.sendMessage({target:'player', tabId, command}).catch(() => null)
      if (command === 'measure') measuring = false
      if (ws !== socket || socket.readyState !== 1) return
      if (!result && command !== 'measure') socket.send('unavailable')
      if (!fullscreen || command !== 'measure') return
      if (manual && !result?.rect) {
        socket.send('unavailable')
        fullscreen = false
        clearInterval(framingTimer)
        return
      }
      const rect = result?.rect?.join(' ') || ''
      if (rect === lastRect) return
      lastRect = rect
      socket.send(rect ? 'crop ' + rect : 'uncrop')
    }
    function framePlayer(manual = false) {
      clearInterval(framingTimer)
      lastRect = ''
      if (!fullscreen) return socket.send('uncrop')
      player('measure', manual)
      framingTimer = setInterval(() => player('measure'), 1000)
    }
    const reconnect = () => retry(socket)
    timer = setTimeout(reconnect, deadline ? Math.min(4000, deadline - Date.now()) : 4000)
    socket.onopen = () => {
      canLaunch = false
      socket.send('auth ' + credential)
    }
    socket.onclose = event => {
      if (socket !== ws) return
      if (event.reason === 'stop') stop()
      else reconnect()
    }
    socket.onmessage = async ({data}) => {
      if (socket !== ws) return
      if (data === 'stop') return stop()
      if (data === 'sleeping') return stop('Réveille la Fire Stick puis réessaie.')
      if (data.startsWith('control ')) {
        if (!remote) return socket.send('disabled')
        const command = data.slice(8)
        if (command === 'fullscreen') {
          fullscreen = !fullscreen
          framePlayer(true)
        } else if (['play','pause','toggle','forward','back'].includes(command)) {
          player(command)
        }
        return
      }
      if (data === 'pair' || data === 'locked') {
        localStorage.removeItem('key')
        return stop(data === 'locked' ? 'Rouvre Chrome2Fire sur la télé.' : 'Vérifie le code affiché sur la télé.')
      }
      if (data === 'busy') {
        if (deadline) return reconnect()
        return stop('La Fire TV est déjà utilisée.')
      }
      try {
        if (data.startsWith('key ')) {
          credential = data.slice(4)
          localStorage.setItem('key', credential)
          if (tabId) socket.send(wake ? 'wake' : 'awake-only')
          update('Fire TV connectée.')
          const connection = await shareTab(stream, socket, status => {
            if (socket !== ws) return
            if (!connected && fullscreen) framePlayer()
            connected = true
            deadline = 0
            clearTimeout(timer)
            update(status)
          }, reconnect, fullHD, adaptive)
          if (socket !== ws) return connection.close()
          peer = connection
        } else if (data.startsWith('ice ')) {
          if (peer) await peer.addIceCandidate({candidate:data.slice(4), sdpMLineIndex:0})
        } else if (data.startsWith('v=0')) {
          await acceptAnswer(peer, data)
        } else if (data === 'failed' || data === 'lost') reconnect()
      } catch {
        reconnect()
      }
    }
  }
  connect()
}

chrome.runtime.onMessage.addListener((message, sender, respond) => {
  if (message.target === 'status') {
    respond(current)
    return
  }
  if (message.target !== 'offscreen') return
  start(message).then(() => respond({status:'Connexion…'}), error => respond({error:error.message}))
  return true
})
