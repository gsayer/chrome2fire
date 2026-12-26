function launchFireTV(address, credential, signal, wake = true) {
  return new Promise(resolve => {
    if (signal.aborted) return resolve(false)
    const socket = new WebSocket('ws://' + address + ':8791')
    const cancel = () => {
      socket.close()
      resolve(false)
    }
    const timeout = setTimeout(cancel, 2500)
    signal.addEventListener('abort', cancel, {once:true})
    socket.onopen = () => socket.send((wake ? 'launch ' : 'awake-only ') + credential)
    socket.onclose = event => {
      clearTimeout(timeout)
      signal.removeEventListener('abort', cancel)
      resolve(event.reason === 'sleeping' ? 'sleeping' : event.code === 1000)
    }
  })
}
