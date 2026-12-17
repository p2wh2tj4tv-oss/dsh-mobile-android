import { writeFileSync } from 'node:fs'

export const name = 'dsh-mobile-login-link'
export const inject = ['webApp', 'webServer']

/**
 * Ask the token authentication plugin for the signed launch URL.
 * Do NOT call loader.await() here: during a hot reload the loader would wait
 * for this plugin and this plugin would wait for the loader (deadlock).
 */
function exportLoginUrl(ctx) {
  try {
    const entries = []
    const base = ctx.webApp.getAdvertisedUrl()
    ctx.emit(ctx.webServer, 'webserver/entry-url', base, entries)
    writeFileSync(
      '/tmp/dsh-mobile-host-login.json',
      JSON.stringify({ generatedAt: new Date().toISOString(), base, entries }, null, 2),
      { mode: 0o600 },
    )
    return entries.length > 0
  } catch (error) {
    ctx.logger.warn('dsh-mobile-login-link: could not export launch link', error)
    return false
  }
}

export function apply(ctx) {
  let attempts = 0
  let timer

  const tryExport = () => {
    attempts += 1
    if (exportLoginUrl(ctx) || attempts >= 30) return
    timer = setTimeout(tryExport, 500)
  }

  // A short timer, not an awaited Loader promise: the other plugins register
  // their entry-url listeners during the same activation pass.
  timer = setTimeout(tryExport, 1000)

  ctx.effect(() => () => {
    if (timer !== undefined) clearTimeout(timer)
  }, 'dsh-mobile-login-link: export launch url')
}
