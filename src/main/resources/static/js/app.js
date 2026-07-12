const form = document.getElementById('analyze-form');
const submitBtn = document.getElementById('submit-btn');
const errorBox = document.getElementById('error-box');
const intakeCard = document.getElementById('intake-card');
const loadingCard = document.getElementById('loading-card');
const resultsCard = document.getElementById('results-card');
const resetBtn = document.getElementById('reset-btn');
const aiStatusNote = document.getElementById('ai-status-note');
const aiToggle = document.getElementById('ai-feedback-toggle');

const CATEGORY_LABELS = {
  contact: 'Contact', summary: 'Summary', experience: 'Experience',
  education: 'Education', skills: 'Skills', projects: 'Projects',
  certifications: 'Certifications'
};

// Check whether the AI feedback feature is configured server-side.
fetch('/api/ai-status')
  .then(r => r.json())
  .then(data => {
    if (data.enabled) {
      aiStatusNote.textContent = '(uses the Anthropic API)';
    } else {
      aiStatusNote.textContent = '(not configured — set ANTHROPIC_API_KEY on the server)';
      aiToggle.disabled = true;
    }
  })
  .catch(() => { aiStatusNote.textContent = '(status unknown)'; });

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  hideError();

  const fileInput = document.getElementById('resume-file');
  if (!fileInput.files.length) return;

  const formData = new FormData();
  formData.append('resume', fileInput.files[0]);
  formData.append('jobDescription', document.getElementById('job-description').value);
  formData.append('includeAiFeedback', aiToggle.checked);

  setLoading(true);

  try {
    const response = await fetch('/api/analyze', { method: 'POST', body: formData });
    const data = await response.json();

    if (!response.ok) {
      throw new Error(data.message || 'Something went wrong analyzing the resume.');
    }

    renderResults(data, fileInput.files[0].name);
  } catch (err) {
    showError(err.message);
    setLoading(false);
  }
});

resetBtn.addEventListener('click', () => {
  form.reset();
  resultsCard.classList.add('hidden');
  intakeCard.classList.remove('hidden');
  hideError();
});

function setLoading(isLoading) {
  submitBtn.disabled = isLoading;
  loadingCard.classList.toggle('hidden', !isLoading);
  if (isLoading) intakeCard.classList.add('hidden');
}

function showError(message) {
  errorBox.textContent = message;
  errorBox.classList.remove('hidden');
}
function hideError() {
  errorBox.classList.add('hidden');
  errorBox.textContent = '';
}

function renderResults(result, filename) {
  setLoading(false);
  intakeCard.classList.add('hidden');
  resultsCard.classList.remove('hidden');

  document.getElementById('filename-line').textContent = filename;

  const stamp = document.getElementById('grade-stamp');
  stamp.className = 'stamp grade-' + result.grade.toLowerCase();
  document.getElementById('grade-letter').textContent = result.grade;
  document.getElementById('grade-score').textContent = `${result.overallScore}/100`;

  const scoreTable = document.getElementById('score-table');
  scoreTable.innerHTML = '';
  Object.entries(result.scores).forEach(([label, score]) => {
    scoreTable.innerHTML += `
      <div class="row-label">${label}</div>
      <div class="row-value">${score}/100</div>`;
  });

  document.getElementById('word-count').textContent = result.wordCount;
  document.getElementById('sections-found').textContent =
    result.sectionsFound.map(s => CATEGORY_LABELS[s] || s).join(', ') || 'none';

  const missingLine = document.getElementById('sections-missing-line');
  if (result.missingSections.length) {
    document.getElementById('sections-missing').textContent =
      result.missingSections.map(s => CATEGORY_LABELS[s] || s).join(', ');
    missingLine.classList.remove('hidden');
  } else {
    missingLine.classList.add('hidden');
  }

  const contactList = document.getElementById('contact-list');
  const contact = result.contactInfo;
  contactList.innerHTML = ['email', 'phone', 'linkedin', 'github'].map(field => {
    const value = contact[field];
    const label = field.charAt(0).toUpperCase() + field.slice(1);
    return `<li class="${value ? 'yes' : 'no'}">${label}: ${value || 'not found'}</li>`;
  }).join('');

  const skillsBlock = document.getElementById('skills-block');
  const skillEntries = Object.entries(result.skillsFound || {});
  if (skillEntries.length) {
    skillsBlock.innerHTML = `<p><strong>${result.totalSkillsFound}</strong> skills detected</p>` +
      skillEntries.map(([category, skills]) => `
        <div class="skill-category">
          <div class="skill-category-name">${category}</div>
          <div class="skill-pills">${skills.map(s => `<span class="skill-pill">${s}</span>`).join('')}</div>
        </div>`).join('');
  } else {
    skillsBlock.innerHTML = '<p class="missing-line">No recognizable skills detected.</p>';
  }

  document.getElementById('bullet-count').textContent = result.bulletCount;
  document.getElementById('strong-verb-count').textContent = result.strongVerbCount;
  document.getElementById('quantified-pct').textContent =
    Math.round(result.quantifiedBulletRatio * 100) + '%';

  const jobMatchRow = document.getElementById('job-match-row');
  if (result.jobMatchScore !== null && result.jobMatchScore !== undefined) {
    jobMatchRow.classList.remove('hidden');
    document.getElementById('job-match-score').textContent = result.jobMatchScore;
    const kwLine = document.getElementById('missing-keywords-line');
    if (result.missingJobKeywords && result.missingJobKeywords.length) {
      document.getElementById('missing-keywords').textContent = result.missingJobKeywords.join(', ');
      kwLine.classList.remove('hidden');
    } else {
      kwLine.classList.add('hidden');
    }
  } else {
    jobMatchRow.classList.add('hidden');
  }

  const suggestionsList = document.getElementById('suggestions-list');
  suggestionsList.innerHTML = result.suggestions.map(s => `<li>${s}</li>`).join('');

  const aiRow = document.getElementById('ai-feedback-row');
  if (result.aiFeedback) {
    aiRow.classList.remove('hidden');
    document.getElementById('ai-feedback-text').textContent = result.aiFeedback;
  } else {
    aiRow.classList.add('hidden');
  }

  resultsCard.scrollIntoView({ behavior: 'smooth', block: 'start' });
}
