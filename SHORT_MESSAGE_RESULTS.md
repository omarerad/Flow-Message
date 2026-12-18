# Short-message auto-translation on emulator-5554

On 2026-12-18, the debug app processed synthetic messages without a supplied source or conversation context. English inputs targeted Bangla. All others targeted English. The first ML Kit candidate can be unsupported (null). Scores describe language identification only. Unknown means the original was preserved. A matching source does not guarantee accurate meaning.

| Expected | Input | ML Kit top | Score | App source | Output |
|---|---|---|---:|---|---|
| en | hi | vi | 0.18 | en | হাই |
| en | Hello | en | 0.511 | en | হ্যালো |
| en | Hey | en | 0.93 | en | আরে |
| en | Thanks | en | 0.705 | Unknown |  |
| en | Good night | en | 0.962 | en | শুভ রাত্রি |
| en | Yes | en | 0.8 | en | হ্যাঁ |
| en | No | es | 0.207 | Unknown |  |
| en | Fine | en | 0.292 | Unknown |  |
| en | Bye | en | 0.338 | Unknown |  |
| en | How are you? | en | 0.997 | en | আপনি কেমন আছেন? |
| es | Hola | es | 0.688 | es | Hi there |
| es | Gracias | es | 0.773 | es | Thanks |
| es | Buenos días | es | 0.999 | es | Good morning |
| es | ¿Cómo estás? | es | 0.989 | es | ¿How are you? |
| fr | Bonjour | fr | 0.847 | fr | Hello |
| fr | Merci | fr | 0.483 | Unknown |  |
| fr | Salut | null | 0.255 | Unknown |  |
| fr | Ça va ? | fr | 0.94 | fr | It's going ? |
| de | Hallo | en | 0.252 | Unknown |  |
| de | Danke | de | 0.633 | Unknown |  |
| de | Guten Morgen | de | 0.942 | de | Good Morning |
| pt | Olá | pt | 0.659 | Unknown |  |
| pt | Obrigado | pt | 0.944 | pt | Thanks |
| pt | Boa noite | pt | 0.966 | pt | Good night |
| bn | হাই | bn | 1 | bn | Hi |
| bn | ধন্যবাদ | bn | 1 | bn | Thank you |
| bn | কেমন আছো? | bn | 1 | bn | How are you? |
| hi | नमस्ते | hi | 0.832 | hi | Hi |
| hi | धन्यवाद | hi | 0.862 | hi | Thank you |
| hi | कैसे हो? | hi | 0.934 | hi | How are you? |
| ar | مرحبا | ar | 0.903 | ar | Hi |
| ar | شكرا | ar | 0.891 | ar | Thank |
| ar | كيف حالك؟ | ar | 0.983 | ar | How you doing؟ |
| ja | こんにちは | ja | 0.999 | ja | Good afternoon |
| ja | ありがとう | ja | 1 | ja | Thanks |
| ja | おはよう | ja | 1 | ja | Good morning |
| ko | 안녕 | ko | 1 | ko | Hi |
| ko | 감사합니다 | ko | 1 | ko | Thank you |
| ko | 잘 지내? | ko | 1 | ko | A good thing? |
| zh | 你好 | zh | 0.986 | zh | Hello |
| zh | 谢谢 | zh | 0.996 | zh | Thank you |
| zh | 早上好 | zh | 0.994 | zh | Good morning |
| tr | Merhaba | tr | 0.843 | tr | Hi |
| tr | Teşekkürler | tr | 0.999 | tr | Thanks |
| tr | Günaydın | tr | 0.625 | Unknown |  |
| id | Halo | null | 0.117 | Unknown |  |
| id | Terima kasih | id | 0.853 | id | Thank you |
| id | Apa kabar? | id | 0.734 | Unknown |  |
| ru | Привет | ru | 0.962 | ru | Hi |
| ru | Спасибо | ru | 0.751 | ru | Thank |
| ru | Доброе утро | ru | 0.835 | ru | Good morning |
