async function shareTab(stream, ws, update, stop, fullHD = false) {
  const connection = new RTCPeerConnection({iceServers:[]})
  try {
    for (const media of stream.getTracks()) connection.addTrack(media, stream)
    const video = connection.getTransceivers().find(t => t.sender.track.kind === 'video')
    video.sender.track.contentHint = 'motion'
    const parameters = video.sender.getParameters()
    parameters.degradationPreference = 'maintain-framerate'
    parameters.encodings[0].maxBitrate = fullHD ? 12000000 : 8000000
    parameters.encodings[0].maxFramerate = 30
    const {width, height} = video.sender.track.getSettings()
    const maxHeight = fullHD ? 1080 : 720
    parameters.encodings[0].scaleResolutionDownBy = Math.max(1, width / (maxHeight * 16 / 9), height / maxHeight)
    await video.sender.setParameters(parameters)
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
        monitorVideo(connection, update)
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

function monitorVideo(peer, update) {
  let slowSamples = 0
  const timer = setInterval(async () => {
    if (peer.signalingState === 'closed') return clearInterval(timer)
    const stats = [...(await peer.getStats()).values()]
    if (peer.connectionState !== 'connected') return
    const video = stats.find(item => item.type === 'outbound-rtp' && item.kind === 'video')
    const source = stats.find(item => item.type === 'media-source' && item.kind === 'video')
    if (!video?.frameWidth || video.framesPerSecond == null) return
    const fps = Math.round(video.framesPerSecond)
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
