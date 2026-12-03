package com.deehem.browser.core

/** Injected JavaScript helpers. All bridge calls carry the per-session token. */
object PageJs {

    fun install(token: String): String = """
        (function(){
          if (window.__deeToken === '$token') return;
          window.__deeToken = '$token';
          window.__deeLastY = window.scrollY;
          window.__deeLastT = 0;
          document.addEventListener('contextmenu', function(e){
            try {
              var t = e.target;
              var a = (t && t.closest) ? t.closest('a') : null;
              var img = (t && t.closest) ? t.closest('img') : null;
              var sel = String(window.getSelection() || '');
              var info = {
                linkUrl: a ? a.href : null,
                imageUrl: img ? (img.currentSrc || img.src) : null,
                anchorText: a ? String(a.innerText || a.href || '').slice(0,140) : null,
                selection: sel.slice(0,400),
                title: document.title || ''
              };
              if (window.Dee) window.Dee.onContext('$token', JSON.stringify(info));
            } catch (err) {}
          }, false);
          window.addEventListener('scroll', function(){
            try {
              var now = Date.now();
              if (now - window.__deeLastT < 120) return;
              window.__deeLastT = now;
              var y = window.scrollY || 0;
              var dy = y - window.__deeLastY;
              if (Math.abs(dy) < 6) return;
              window.__deeLastY = y;
              if (window.Dee) window.Dee.onScroll('$token', dy);
            } catch (e) {}
          }, {passive:true});
          window.__deeMute = function(m){
            try {
              document.querySelectorAll('audio,video').forEach(function(el){ try { el.muted = m; } catch(e){} });
              if (!window.__deeObserver) {
                window.__deeObserver = new MutationObserver(function(){
                  document.querySelectorAll('audio,video').forEach(function(el){ try { el.muted = window.__deeMutedFlag; } catch(e){} });
                });
                window.__deeObserver.observe(document.documentElement, {childList:true, subtree:true});
              }
              window.__deeMutedFlag = m;
            } catch(e) {}
          };
          window.__deePageText = function(){ try { return document.body ? document.body.innerText : ''; } catch(e){ return ''; } };
          window.__deeMeta = function(){
            try {
              return JSON.stringify({
                title: document.title || '',
                url: location.href,
                hasArticle: !!document.querySelector('article') || document.body.innerText.length > 1200
              });
            } catch(e){ return ''; }
          };
          setTimeout(function(){
            try {
              if (location.hostname.indexOf('accounts.google.com') >= 0 && document.body) {
                var txt = document.body.innerText || '';
                if (txt.indexOf('disallowed_useragent') >= 0 || txt.toLowerCase().indexOf('may not be secure') >= 0) {
                  if (window.Dee) window.Dee.onGoogleBlocked('$token');
                }
              }
            } catch(e) {}
          }, 1500);
        })();
    """.trimIndent()

    fun readabilityBootstrap(readability: String): String = """
        try {
        $readability
        } catch (e) {}
        window.__deeReader = function(){
          try {
            var clone = document.cloneNode(true);
            var art = new Readability(clone, { charThreshold: 200, keepClasses: false }).parse();
            if (!art || !art.content) return '';
            return JSON.stringify({
              title: art.title || document.title || '',
              byline: art.byline || art.siteName || '',
              content: art.content || '',
              url: location.href
            });
          } catch (e) { return ''; }
        };
    """.trimIndent()

    fun extractReader(): String = "window.__deeReader ? window.__deeReader() : ''"

    fun blobFetch(token: String, url: String): String {
        val safe = url.replace("\\", "\\\\").replace("'", "\\'")
        return """
            (function(){
              try {
                fetch('$safe').then(function(r){ return r.blob(); }).then(function(b){
                  var fr = new FileReader();
                  fr.onload = function(){
                    var s = String(fr.result || '');
                    var i = s.indexOf(',');
                    if (window.Dee) window.Dee.onBlob('$token', b.name || 'download.bin', b.type || 'application/octet-stream', s.substring(i + 1));
                  };
                  fr.readAsDataURL(b);
                }).catch(function(){ if (window.Dee) window.Dee.onBlobError('$token'); });
              } catch (e) {
                if (window.Dee) window.Dee.onBlobError('$token');
              }
            })();
        """.trimIndent()
    }

    fun mute(muted: Boolean): String = "window.__deeMute && window.__deeMute($muted);"

    fun scrollBy(dy: Float): String = "window.scrollBy(0, ${dy.toInt()});"

    fun pageText(): String = "window.__deePageText ? window.__deePageText() : '';"

    fun cosmeticHide(): String =
        "(function(){var s=document.createElement('style');s.textContent=window.__deeCss||'';document.documentElement.appendChild(s);})();"
}
