const http = require('node:http')
const net = require('node:net')
const fs = require('node:fs')
const os = require('node:os')
const {randomUUID} = require('node:crypto')
const {execFile} = require('node:child_process')
const {WebSocketServer} = require('ws')
const adb = os.homedir() + '/Library/Android/sdk/platform-tools/adb'
if (fs.existsSync('.env')) process.loadEnvFile('.env')
const stick = process.env.FIRE_TV_ADDRESS
if (!stick) throw Error('Renseigne FIRE_TV_ADDRESS dans le fichier .env.')
const local = '127.0.0.1:8787'
const host = os.networkInterfaces().en0?.find(i => i.family === 'IPv4')?.address
if (!host) throw Error('Connecte le Mac au Wi-Fi.')

function launch(mac) {
  const token = mac.token = randomUUID()
  const timeout = setTimeout(() => {
    if (mac.token === token) {
      delete mac.token
      mac.send('failed')
    }
  }, 12000)
  timeout.unref()
  execFile(adb, ['connect', stick], {timeout: 5000}, (error, output) => {
    if (error || !output.includes('connected to ' + stick) || mac.token !== token) return
    execFile(adb, ['-s', stick, 'shell', 'am', 'start', '-n', 'local.chrome2fire/.Receiver',
      '--es', 'host', host, '--es', 'token', token], {timeout: 5000})
  })
}

const server = http.createServer((req, res) => {
  if (req.headers.host !== local || !['/', '/rtc.js'].includes(req.url)) return res.writeHead(404).end()
  res.writeHead(200, {'Content-Type': req.url === '/' ? 'text/html; charset=utf-8' : 'text/javascript',
    'Cache-Control':'no-store', 'X-Frame-Options':'DENY'})
  res.end(fs.readFileSync(req.url === '/' ? 'index.html' : 'extension/rtc.js'))
})
const sockets = new WebSocketServer({noServer:true, maxPayload:4000000})
server.on('upgrade', (req, socket, head) => {
  if (req.headers.host !== local || !['http://' + local, 'chrome-extension://gceoefmjenfafeeliodlgkjmckeobgnf'].includes(req.headers.origin)) return socket.destroy()
  sockets.handleUpgrade(req, socket, head, mac => {
    mac.on('close', () => mac.tv?.destroy())
    mac.on('error', () => mac.terminate())
    mac.on('message', (data, binary) => {
      if (!binary && data.toString() === 'open' && !mac.tv) return launch(mac)
      if (!mac.tv || binary || !data.length || data.length > 100000) return
      if (mac.tv.writableLength > 2000000) return mac.tv.destroy()
      const header = Buffer.alloc(4)
      header.writeUInt32BE(data.length)
      mac.tv.cork()
      mac.tv.write(header)
      mac.tv.write(data)
      mac.tv.uncork()
    })
  })
})
net.createServer(tv => {
  let token = ''
  let mac
  let response = Buffer.alloc(0)
  tv.setTimeout(8000, () => tv.destroy())
  tv.on('error', () => tv.destroy())
  tv.on('close', () => {
    if (mac) {
      mac.tv = null
      mac.send('lost')
    }
  })
  tv.on('data', data => {
    if (mac) {
      response = Buffer.concat([response, data])
      if (response.length < 4) return
      const length = response.readUInt32BE()
      if (length > 100000) return tv.destroy()
      if (response.length < length + 4) return
      mac.send(response.toString('utf8', 4, length + 4))
      response = response.subarray(length + 4)
      return
    }
    token += data.toString('ascii')
    if (token.length < 36) return
    mac = [...sockets.clients].find(client => client.token === token)
    if (!mac) return tv.destroy()
    delete mac.token
    mac.tv = tv
    tv.setTimeout(0)
    tv.setNoDelay(true)
    mac.send('paired')
  })
}).listen(8788, host)
server.listen(8787, '127.0.0.1', () => {
  console.log('Chrome2Fire http://' + local)
  if (process.argv.includes('--open')) execFile('open', ['-a','Google Chrome','http://' + local + '/#connect'])
})
