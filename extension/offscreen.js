let stream, peer, ws, timer, launch
let current = {}
let casting = false
let connected = false

function update(status, error = false) {
  current = {status, casting, connected, error}
  chrome.runtime.sendMessage(current).catch(() => {})
}

function disconnect() {
  clearTimeout(timer)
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

async function start({streamId}) {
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
      await launchFireTV(address, credential, launch.signal).catch(() => false)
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
          update('Fire TV connectée.')
          const connection = await shareTab(stream, socket, status => {
            if (socket !== ws) return
            connected = true
            deadline = 0
            clearTimeout(timer)
            update(status)
          }, reconnect, fullHD)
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
