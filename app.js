const player = document.querySelector('#player');
const empty = document.querySelector('#video-empty');
const fileInput = document.querySelector('#video-file');
const transcript = [
  [0, 'Welcome. In this lesson, we will build a simple practice for focused work.'],
  [18, 'Focus is easier when we decide what deserves our attention before we begin.'],
  [38, 'Start by removing visible distractions and choosing one small, concrete outcome.'],
  [62, 'A short, repeatable routine is more useful than waiting for perfect motivation.'],
  [88, 'At the end, reflect on what helped and adjust the next session.']
];
let bookmarks = JSON.parse(localStorage.getItem('learn-vlc-bookmarks') || '[]');
let notes = JSON.parse(localStorage.getItem('learn-vlc-notes') || '[]');
let savedProgress = Number(localStorage.getItem('learn-vlc-progress') || 0);

const formatTime = seconds => {
  seconds = Math.max(0, Math.floor(seconds || 0));
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
};
function renderTranscript(filter = '') {
  const query = filter.toLowerCase();
  document.querySelector('#transcript').innerHTML = transcript
    .filter(([, text]) => text.toLowerCase().includes(query))
    .map(([time, text]) => `<div class="transcript-line" data-time="${time}"><span class="timestamp">${formatTime(time)}</span>${text}</div>`).join('') || '<p class="empty-state">No matching transcript lines.</p>';
  document.querySelectorAll('.transcript-line').forEach(line => line.addEventListener('click', () => { player.currentTime = Number(line.dataset.time); player.play(); }));
}
function renderBookmarks() {
  document.querySelector('#bookmark-count').textContent = bookmarks.length;
  document.querySelector('#bookmarks').innerHTML = bookmarks.length ? bookmarks.map((b, i) => `<div class="bookmark"><button data-time="${b.time}" class="bookmark-jump">${formatTime(b.time)}</button><span>${b.label}</span><button data-index="${i}" class="bookmark-delete">×</button></div>`).join('') : 'Bookmarks will appear here.';
  document.querySelectorAll('.bookmark-jump').forEach(b => b.onclick = () => { player.currentTime = Number(b.dataset.time); player.play(); });
  document.querySelectorAll('.bookmark-delete').forEach(b => b.onclick = () => { bookmarks.splice(Number(b.dataset.index), 1); save(); renderBookmarks(); });
}
function renderNotes() {
  const existing = document.querySelector('#bookmarks');
  notes.forEach(n => { if (!document.querySelector(`[data-note-id="${n.id}"]`)) { const el = document.createElement('div'); el.className = 'note-item'; el.dataset.noteId = n.id; el.innerHTML = `<small>Note at ${formatTime(n.time)}</small>${n.text}`; existing.parentElement.appendChild(el); } });
}
function save() { localStorage.setItem('learn-vlc-bookmarks', JSON.stringify(bookmarks)); localStorage.setItem('learn-vlc-notes', JSON.stringify(notes)); }
function updateProgress() { const percent = player.duration ? Math.round((player.currentTime / player.duration) * 100) : savedProgress; document.querySelector('#progress-percent').textContent = `${percent}%`; document.querySelector('#course-progress-label').textContent = `${percent}% complete`; localStorage.setItem('learn-vlc-progress', percent); document.querySelector('#current-time').textContent = formatTime(player.currentTime); }

fileInput.addEventListener('change', () => { const file = fileInput.files[0]; if (!file) return; player.src = URL.createObjectURL(file); empty.hidden = true; player.play().catch(() => {}); });
player.addEventListener('timeupdate', updateProgress); player.addEventListener('loadedmetadata', updateProgress);
document.querySelector('#speed-select').addEventListener('change', e => player.playbackRate = Number(e.target.value));
document.querySelector('#bookmark-button').addEventListener('click', () => { bookmarks.push({ time: player.currentTime, label: `Lesson bookmark ${bookmarks.length + 1}` }); save(); renderBookmarks(); });
const dialog = document.querySelector('#note-dialog');
document.querySelector('#note-button').addEventListener('click', () => { document.querySelector('#note-time').textContent = formatTime(player.currentTime); document.querySelector('#note-text').value = ''; dialog.showModal(); });
document.querySelector('#note-form').addEventListener('submit', e => { if (e.submitter.value !== 'save') return; const text = document.querySelector('#note-text').value.trim(); if (text) { notes.push({ id: Date.now(), time: player.currentTime, text }); save(); renderNotes(); } });
document.querySelector('#transcript-search').addEventListener('input', e => renderTranscript(e.target.value));
document.querySelector('#quiz-button').addEventListener('click', () => { const selected = document.querySelector('input[name="quiz"]:checked'); document.querySelector('#quiz-result').textContent = !selected ? 'Choose an answer first.' : selected.value === 'right' ? 'Correct — preparation protects attention.' : 'Not quite. Try removing distractions before you begin.'; });
document.addEventListener('keydown', e => { if (e.target.matches('input, textarea, select')) return; if (e.key.toLowerCase() === 'b') document.querySelector('#bookmark-button').click(); if (e.key.toLowerCase() === 'n') document.querySelector('#note-button').click(); });
renderTranscript(); renderBookmarks(); renderNotes(); updateProgress();
