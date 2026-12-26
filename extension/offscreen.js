let stream, peer, ws
let currentStatus = ''
function update(status) {
  currentStatus = status
  chrome.runtime.sendMessage({status}).catch(() => {})
}
function stop() {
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
  ws = new WebSocket('ws://127.0.0.1:8787')
  ws.onopen = () => ws.send('open')
  ws.onclose = () => {
    stop()
    update('Connexion fermée. Lance Chrome2Fire sur le Mac.')
  }
  ws.onmessage = async ({data}) => {
    if (data === 'paired') {
      if (url) ws.send('video ' + url)
      else peer = await shareTab(stream, ws, update, stop, fullHD)
    } else if (data.startsWith('ice ')) {
      if (peer) await peer.addIceCandidate({candidate:data.slice(4), sdpMLineIndex:0})
    } else if (data.startsWith('v=0')) {
      await acceptAnswer(peer, data)
    } else if (data === 'playing') update('Lecture sur la TV.')
    else if (data === 'ended') update('Vidéo terminée.')
    else if (data === 'unavailable') update('Vidéo inaccessible. Essaie le mode onglet.')
    else if (data === 'failed' || data === 'lost') ws.close()
  }
}
chrome.runtime.onMessage.addListener((message, sender, respond) => {
  if (message.target === 'status') {
    respond({status:currentStatus})
    return
  }
  if (message.target !== 'offscreen') return
  start(message).then(() => respond({status:'Connexion…'}), error => respond({error:error.message}))
  return true
})
