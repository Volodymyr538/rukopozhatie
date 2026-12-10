export class ApiError extends Error {
  constructor(status, message, code = 'ERROR') {
    super(message)
    this.status = status
    this.code = code
  }
}

export function errorHandler(err, req, res, next) {
  if (res.headersSent) return next(err)
  if (err && (err.name === 'MulterError' || String(err.code || '').startsWith('LIMIT_'))) {
    return res.status(400).json({ error: 'Файл слишком большой или повреждён', code: 'UPLOAD' })
  }
  const status = err.status || 500
  if (status >= 500) console.error('[error]', err)
  res.status(status).json({
    error: status >= 500 ? 'Внутренняя ошибка сервера' : err.message,
    code: err.code || (status >= 500 ? 'INTERNAL' : 'ERROR'),
  })
}

export const wrap = (fn) => (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next)

export const bad = (message, code = 'BAD_REQUEST') => new ApiError(400, message, code)
export const notFound = (message = 'Не найдено', code = 'NOT_FOUND') => new ApiError(404, message, code)
export const forbidden = (message = 'Недостаточно прав', code = 'FORBIDDEN') => new ApiError(403, message, code)
export const conflict = (message = 'Конфликт', code = 'CONFLICT') => new ApiError(409, message, code)
