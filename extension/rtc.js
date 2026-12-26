async function shareTab(stream, ws, update, stop) {
    const connection = new RTCPeerConnection({iceServers:[]})
    for (const media of stream.getTracks()) connection.addTrack(media, stream)
    const video = connection.getTransceivers().find(t => t.sender.track.kind === 'video')
    video.sender.track.contentHint = 'motion'
    const parameters = video.sender.getParameters()
    parameters.degradationPreference = 'maintain-framerate'
    parameters.encodings[0].maxBitrate = 5000000
    await video.sender.setParameters(parameters)
    const codecs = RTCRtpSender.getCapabilities('video').codecs
    video.setCodecPreferences(codecs.filter(c => c.mimeType === 'video/H264'))
    connection.onconnectionstatechange = () => {
      if (connection.signalingState === "closed") return
      if (connection.connectionState === 'connected') update('Lecture sur la TV. Garde cet onglet ouvert.')
      if (connection.connectionState === 'failed') stop()
    }
    connection.onicecandidate = ({candidate}) => {
      if (candidate && candidate.sdpMLineIndex === 0 && ws.readyState === 1)
        ws.send('ice ' + candidate.candidate)
    }
    await connection.setLocalDescription(await connection.createOffer())
    ws.send(connection.localDescription.sdp)
    return connection
}

function acceptAnswer(peer, sdp) {
  // Start at a LAN-appropriate rate and let Chrome adapt to congestion.
  const answer = sdp.replace(/(a=fmtp:\d+ [^\r\n]*profile-level-id=[^\r\n]*)/g,
    '$1;x-google-start-bitrate=3500')
  return peer.setRemoteDescription({type:'answer', sdp:answer})
}
