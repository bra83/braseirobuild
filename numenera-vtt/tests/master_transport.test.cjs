const test=require('node:test'),assert=require('node:assert/strict'),S=require('../app/src/main/assets/stream-text.js');
test('SSE frames handle fragmentation, CRLF, multiple data lines and EOF',()=>{const got=[];const p=S.createSseParser(x=>got.push(x));for(const s of ['data: {"a":','1}\r\n\r','\ndata: {"b":\n','data: 2}\n\n','data: {"c":3}'])p.push(s);p.end();assert.deepEqual(got,[{a:1},{b:2},{c:3}])});
test('SSE rejects malformed events instead of swallowing errors',()=>{const p=S.createSseParser(()=>{});assert.throws(()=>p.push('data: malformed\n\n'))});
