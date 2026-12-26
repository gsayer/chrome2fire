const profiles = [
  {height:540, bitrate:3500000},
  {height:720, bitrate:8000000},
  {height:1080, bitrate:12000000}
]

async function setProfile(sender, level) {
  const {height:maxHeight, bitrate} = profiles[level]
  const {width, height} = sender.track.getSettings()
  const parameters = sender.getParameters()
  parameters.degradationPreference = 'maintain-framerate'
  const encoding = parameters.encodings[0]
  encoding.maxBitrate = bitrate
  encoding.maxFramerate = 30
  encoding.scaleResolutionDownBy = Math.max(1, width / (maxHeight * 16 / 9), height / maxHeight)
  await sender.setParameters(parameters)
}

async function shareTab(stream, ws, update, stop, fullHD = false, adaptive = false) {
  const connection = new RTCPeerConnection({iceServers:[]})
  try {
    for (const media of stream.getTracks()) connection.addTrack(media, stream)
    const video = connection.getTransceivers().find(t => t.sender.track.kind === 'video')
    video.sender.track.contentHint = 'motion'
    const ceiling = fullHD ? 2 : 1
    await setProfile(video.sender, ceiling)
    const codecs = RTCRtpSender.getCapabilities('video').codecs
    video.setCodecPreferences(codecs.filter(c => c.mimeType === 'video/H264'))
    let monitoring = false
    let disconnectTimer
    connection.onconnectionstatechange = () => {
      clearTimeout(disconnectTimer)
      if (connection.signalingState === 'closed') return
      if (connection.connectionState === 'disconnected') {
        disconnectTimer = setTimeout(() => {
          if (connection.connectionState === 'disconnected') stop()
        }, 2000)
      }
      if (connection.connectionState === 'connected' && !monitoring) {
        monitoring = true
        update('Lecture sur la TV.')
        monitorVideo(connection, update, video.sender, ceiling, adaptive)
      }
      if (connection.connectionState === 'failed') stop()
    }
    connection.onicecandidate = ({candidate}) => {
      if (candidate && candidate.sdpMLineIndex === 0 && ws.readyState === 1)
        ws.send('ice ' + candidate.candidate)
    }
    await connection.setLocalDescription(await connection.createOffer())
    if (ws.readyState !== 1) throw Error('Connexion interrompue.')
    ws.send(connection.localDescription.sdp)
    return connection
  } catch (error) {
    connection.close()
    throw error
  }
}

function monitorVideo(peer, update, sender, ceiling, adaptive) {
  let slowSamples = 0
  let level = ceiling
  let poor = 0
  let stable = 0
  const timer = setInterval(async () => {
    if (peer.signalingState === 'closed') return clearInterval(timer)
    const stats = [...(await peer.getStats()).values()]
    if (peer.connectionState !== 'connected') return
    const video = stats.find(item => item.type === 'outbound-rtp' && item.kind === 'video')
    const source = stats.find(item => item.type === 'media-source' && item.kind === 'video')
    if (!video?.frameWidth || video.framesPerSecond == null) return
    const fps = Math.round(video.framesPerSecond)
    if (adaptive) {
      const report = stats.find(item => item.type === 'remote-inbound-rtp' && item.localId === video.id)
      const limited = video.qualityLimitationReason === 'bandwidth' || video.qualityLimitationReason === 'cpu'
      const congested = limited || report?.fractionLost > 0.035 || report?.roundTripTime > 0.18
      poor = congested ? poor + 1 : 0
      stable = !congested && fps >= 12 ? stable + 1 : 0
      // Step down after 4 s of congestion. Wait for 16 s of stability before trying a higher level.
      const next = poor >= 2 ? Math.max(0, level - 1) : stable >= 8 ? Math.min(ceiling, level + 1) : level
      if (next !== level) {
        poor = stable = 0
        try {
          await setProfile(sender, next)
          level = next
        } catch {
          // Keep the negotiated settings if the encoder rejects a live change.
          adaptive = false
        }
      }
    }
    const details = `Envoi • ${video.frameWidth} × ${video.frameHeight} • ${fps} images/s`
    slowSamples = source?.framesPerSecond < 12 && fps < 12 ? slowSamples + 1 : 0
    update(slowSamples >= 2
      ? details + ' — Si la vidéo joue, remets son onglet au premier plan.'
      : details)
  }, 2000)
}

function acceptAnswer(peer, sdp) {
  // Start at a LAN-appropriate rate and let Chrome adapt to congestion.
  const answer = sdp.replace(/(a=fmtp:\d+ [^\r\n]*profile-level-id=[^\r\n]*)/g,
    '$1;x-google-start-bitrate=6000')
  return peer.setRemoteDescription({type:'answer', sdp:answer})
}
