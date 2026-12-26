let stream, peer, ws
let currentStatus = ''
let casting = false
function update(status) {
  currentStatus = status
  chrome.runtime.sendMessage({status, casting}).catch(() => {})
}
function stop() {
  casting = false
  stream?.getTracks().forEach(track => track.stop())
  peer?.close()
  ws?.close()
}
async function start({streamId, url}) {
  const fullHD = localStorage.getItem('fullHD') === 'true'
  if (streamId) {
    const source = {mandatory:{chromeMediaSource:'tab', chromeMediaSourceId:streamId}}
    stream = await navigator.mediaDevices.getUserMedia({video:source, audio:source})
    stream.getVideoTracks()[0].onended = stop
  }
  const address = localStorage.getItem('address')
  const credential = localStorage.getItem('code') || localStorage.getItem('key')
  localStorage.removeItem('code')
  if (!address || !credential) {
    stop()
    throw Error('Associe ta Fire TV depuis le menu Chrome2Fire.')
  }
  if (!/^(?:192\.168\.|10\.|172\.(?:1[6-9]|2\d|3[01])\.)[0-9.]+$/.test(address)) {
    stop()
    throw Error('Vérifie l’adresse affichée sur la télé.')
  }
  casting = true
  ws = new WebSocket('ws://' + address + ':8789')
  let failure = 'Ouvre Chrome2Fire sur la télé et vérifie le Wi-Fi.'
  ws.onopen = () => ws.send('auth ' + credential)
  ws.onclose = () => {
    stop()
    update(failure)
  }
  ws.onmessage = async ({data}) => {
    if (data === 'pair' || data === 'locked') {
      localStorage.removeItem('key')
      failure = data === 'locked' ? 'Rouvre Chrome2Fire sur la télé.' : 'Vérifie le code affiché sur la télé.'
    } else if (data === 'busy') {
      failure = 'La Fire TV est déjà utilisée.'
    } else if (data.startsWith('key ')) {
      localStorage.setItem('key', data.slice(4))
      failure = 'Connexion interrompue.'
      update('Fire TV connectée.')
      if (url) ws.send('video ' + url)
      else peer = await shareTab(stream, ws, update, stop, fullHD)
    } else if (data.startsWith('ice ')) {
      if (peer) await peer.addIceCandidate({candidate:data.slice(4), sdpMLineIndex:0})
    } else if (data.startsWith('v=0')) {
      await acceptAnswer(peer, data)
    } else if (data === 'playing') update('Lecture sur la TV.')
    else if (data === 'ended' || data === 'unavailable') {
      failure = data === 'ended' ? 'Vidéo terminée.' : 'Vidéo inaccessible. Essaie le mode onglet.'
      ws.close()
    } else if (data === 'failed' || data === 'lost') ws.close()
  }
}
chrome.runtime.onMessage.addListener((message, sender, respond) => {
  if (message.target === 'status') {
    respond({status:currentStatus, casting})
    return
  }
  if (message.target !== 'offscreen') return
  start(message).then(() => respond({status:'Connexion…'}), error => respond({error:error.message}))
  return true
})
