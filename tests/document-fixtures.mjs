function pdf(objects) {
  const parts = [Buffer.from('%PDF-1.4\n')];
  const offsets = [0];
  let length = parts[0].length;
  for (const [index, object] of objects.entries()) {
    offsets.push(length);
    const pieces = [Buffer.from((index + 1) + ' 0 obj\n'), Buffer.from(object), Buffer.from('\nendobj\n')];
    parts.push(...pieces);
    length += pieces.reduce((count, bytes) => count + bytes.length, 0);
  }
  const table = offsets.slice(1).map(offset => String(offset).padStart(10, '0') + ' 00000 n \n').join('');
  parts.push(Buffer.from(
    'xref\n0 ' + offsets.length + '\n0000000000 65535 f \n' + table +
    'trailer\n<< /Size ' + offsets.length + ' /Root 1 0 R >>\nstartxref\n' + length + '\n%%EOF\n',
  ));
  return Buffer.concat(parts);
}

function stream(data, extra = '') {
  return Buffer.concat([Buffer.from('<< /Length ' + data.length + ' ' + extra + ' >>\nstream\n'),
    Buffer.from(data), Buffer.from('\nendstream')]);
}

export function textPdf(lines) {
  const commands = lines.map(line => '(' + line.replace(/[\\()]/g, '\\$&') + ') Tj T*').join('\n');
  return pdf([
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    stream(Buffer.from('BT /F1 20 Tf 30 TL 55 720 Td\n' + commands + '\nET')),
  ]);
}

export function scannedPdf(jpeg, width, height) {
  return pdf([
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 500 200] /Resources << /XObject << /I1 4 0 R >> >> /Contents 5 0 R >>',
    stream(jpeg, '/Type /XObject /Subtype /Image /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Width ' + width + ' /Height ' + height),
    stream(Buffer.from('q 500 0 0 200 0 0 cm /I1 Do Q')),
  ]);
}
