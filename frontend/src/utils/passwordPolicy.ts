export const passwordGuidance = 'Use de 15 a 256 caracteres. Você pode usar uma frase com espaços ou colar uma senha do seu gerenciador.'

export function validateNewPassword(value: string) {
  const length = Array.from(value.normalize('NFC')).length
  if (length < 15 || length > 256) throw new Error(passwordGuidance)
}
