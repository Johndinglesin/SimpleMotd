const byId = id => document.getElementById(id);
let data;
let password = '';
let selected = 0;
let saveTimer;
let saveChain = Promise.resolve();
let saveSequence = 0;
let iconUrl = '';
let iconRequest = 0;
const defaultIcon = 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" shape-rendering="crispEdges"><path fill="#477238" d="M0 8h64v16H0z"/><path fill="#6a9144" d="M0 8h64v7H0z"/><path fill="#765b3a" d="M0 24h64v40H0z"/><path fill="#91704a" d="M8 32h8v8H8zm24 8h8v8h-8zm16-16h8v8h-8z"/><path fill="#5a452e" d="M20 24h8v8h-8zm28 24h8v8h-8z"/></svg>');

async function request(url, options = {}) {
  const headers = new Headers(options.headers || {});
  headers.set('X-SimpleMotd-Password', password);
  const response = await fetch(url, { ...options, headers });
  if (!response.ok) {
    const error = new Error(await response.text());
    error.status = response.status;
    throw error;
  }
  if (response.status === 204) return null;
  if (response.headers.get('Content-Type')?.includes('application/json')) return response.json();
  return response;
}

function profileInEditor() {
  return data.motds[data.rotation ? selected : data.active];
}

function render() {
  if (!data) return;
  if (!data.rotation) selected = data.active;
  selected = Math.max(0, Math.min(selected, data.motds.length - 1));
  byId('rotation').checked = data.rotation;
  byId('profiles').replaceChildren();

  const visibleProfiles = data.rotation ? data.motds.map((profile, index) => ({ profile, index })) : [{ profile: data.motds[data.active], index: data.active }];
  visibleProfiles.forEach(({ profile, index }) => {
    const tab = document.createElement('div');
    tab.className = 'profile-tab';
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'profile' + (index === selected ? ' active' : '');
    button.textContent = profile.name || `MOTD ${index + 1}`;
    button.onclick = () => {
      selected = index;
      render();
    };
    tab.append(button);
    if (data.rotation && data.motds.length > 1) {
      const remove = document.createElement('button');
      remove.type = 'button';
      remove.className = 'remove-profile';
      remove.textContent = '×';
      remove.title = `Delete ${profile.name}`;
      remove.setAttribute('aria-label', `Delete ${profile.name}`);
      remove.onclick = event => {
        event.stopPropagation();
        deleteProfile(index);
      };
      tab.append(remove);
    }
    byId('profiles').append(tab);
  });

  if (data.rotation) {
    const add = document.createElement('button');
    add.type = 'button';
    add.className = 'profile add';
    add.textContent = '+';
    add.setAttribute('aria-label', 'Add MOTD');
    add.disabled = data.motds.length >= 12;
    add.onclick = addProfile;
    byId('profiles').append(add);
  }

  byId('status').textContent = 'Connected';
  fillEditor();
}

function paintLine(index) {
  const profile = profileInEditor();
  const gradient = profile.gradients[index];
  byId(`solidWrap${index}`).hidden = gradient;
  byId(`gradientWrap${index}`).hidden = !gradient;
  byId(`colorMode${index}`).value = gradient ? 'gradient' : 'solid';
  byId(`color${index}`).value = profile.colors[index];
  byId(`gradientStart${index}`).value = profile.gradientStarts[index];
  byId(`gradientEnd${index}`).value = profile.gradientEnds[index];
  byId(`gradientScale${index}`).style.background = `linear-gradient(90deg, ${profile.gradientStarts[index]}, ${profile.gradientEnds[index]})`;
}

function fillEditor() {
  const profile = profileInEditor();
  if (!profile) return;
  byId('motdName').value = profile.name;
  byId('lineOne').value = profile.lines[0] || '';
  byId('lineTwo').value = profile.lines[1] || '';
  paintLine(0);
  paintLine(1);
  byId('iconThumb').hidden = !profile.icon;
  byId('clearIcon').disabled = !profile.icon;
  showProfileIcon(profile);
  updatePreview();
}

async function showProfileIcon(profile) {
  const requestId = ++iconRequest;
  if (iconUrl) URL.revokeObjectURL(iconUrl);
  iconUrl = '';
  if (!profile.icon) {
    byId('iconThumb').removeAttribute('src');
    byId('previewIcon').src = defaultIcon;
    byId('previewIcon').hidden = false;
    return;
  }
  try {
    const response = await request(`/api/icon?id=${encodeURIComponent(profile.id)}`);
    const nextUrl = URL.createObjectURL(await response.blob());
    if (requestId !== iconRequest) {
      URL.revokeObjectURL(nextUrl);
      return;
    }
    iconUrl = nextUrl;
    byId('iconThumb').src = iconUrl;
    byId('previewIcon').src = iconUrl;
    byId('previewIcon').hidden = false;
  } catch {
    if (requestId !== iconRequest) return;
    byId('iconThumb').hidden = true;
    byId('previewIcon').src = defaultIcon;
    byId('previewIcon').hidden = false;
  }
}

function stylePreviewLine(elementId, text, profile, index) {
  const element = byId(elementId);
  const gradient = profile.gradients[index];
  element.textContent = text || ' ';
  if (gradient) {
    element.style.color = 'transparent';
    element.style.backgroundImage = `linear-gradient(90deg, ${profile.gradientStarts[index]}, ${profile.gradientEnds[index]})`;
    element.style.backgroundClip = 'text';
    element.style.webkitBackgroundClip = 'text';
  } else {
    element.style.color = profile.colors[index];
    element.style.backgroundImage = 'none';
  }
}

function updatePreview() {
  if (!data) return;
  const profile = profileInEditor();
  profile.name = byId('motdName').value || 'MOTD';
  profile.lines = [byId('lineOne').value, byId('lineTwo').value];
  for (let index = 0; index < 2; index++) {
    profile.gradients[index] = byId(`colorMode${index}`).value === 'gradient';
    profile.colors[index] = byId(`color${index}`).value;
    profile.gradientStarts[index] = byId(`gradientStart${index}`).value;
    profile.gradientEnds[index] = byId(`gradientEnd${index}`).value;
    byId(`gradientScale${index}`).style.background = `linear-gradient(90deg, ${profile.gradientStarts[index]}, ${profile.gradientEnds[index]})`;
  }
  stylePreviewLine('previewLineOne', profile.lines[0], profile, 0);
  stylePreviewLine('previewLineTwo', profile.lines[1], profile, 1);
}

function scheduleSave() {
  updatePreview();
  byId('saved').textContent = 'Saving';
  clearTimeout(saveTimer);
  saveTimer = setTimeout(save, 300);
}

function save() {
  if (!data) return Promise.resolve();
  if (!data.rotation) data.active = selected;
  const sequence = ++saveSequence;
  const payload = JSON.stringify(data);
  saveChain = saveChain.then(() => request('/api/settings', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: payload
  })).then(() => {
    if (sequence === saveSequence) byId('saved').textContent = 'Saved';
  }).catch(error => {
    if (sequence === saveSequence) byId('saved').textContent = error.status === 401 ? 'Password changed; refresh to sign in' : 'Could not save';
  });
  return saveChain;
}

async function addProfile() {
  if (data.motds.length >= 12) return;
  data.motds.push({
    id: crypto.randomUUID(),
    name: `MOTD ${data.motds.length + 1}`,
    lines: ['', ''],
    colors: ['#FFFFFF', '#FFFFFF'],
    gradients: [false, false],
    gradientStarts: ['#EEEEEE', '#EEEEEE'],
    gradientEnds: ['#777777', '#777777'],
    icon: ''
  });
  selected = data.motds.length - 1;
  render();
  await save();
}

async function deleteProfile(index) {
  if (data.motds.length < 2) return;
  data.motds.splice(index, 1);
  if (data.active > index) data.active--;
  else if (data.active >= data.motds.length) data.active = data.motds.length - 1;
  if (selected > index) selected--;
  else if (selected >= data.motds.length) selected = data.motds.length - 1;
  render();
  await save();
}

async function uploadIcon(file) {
  const profile = profileInEditor();
  clearTimeout(saveTimer);
  await save();
  const form = new FormData();
  form.append('icon', file);
  try {
    const result = await request(`/api/icon?id=${encodeURIComponent(profile.id)}`, { method: 'POST', body: form });
    profile.icon = result.icon;
    fillEditor();
    byId('saved').textContent = 'Icon saved';
  } catch (error) {
    byId('saved').textContent = error.status === 401 ? 'Password changed; refresh to sign in' : error.message || 'Could not upload image';
  }
}

async function clearIcon() {
  const profile = profileInEditor();
  clearTimeout(saveTimer);
  await save();
  try {
    await request(`/api/icon?id=${encodeURIComponent(profile.id)}`, { method: 'DELETE' });
    profile.icon = '';
    fillEditor();
    byId('saved').textContent = 'Saved';
  } catch {
    byId('saved').textContent = 'Could not update icon';
  }
}

byId('loginForm').onsubmit = async event => {
  event.preventDefault();
  password = byId('password').value;
  byId('loginError').hidden = true;
  byId('status').textContent = 'Checking';
  try {
    data = await request('/api/settings');
    selected = data.active;
    byId('login').hidden = true;
    byId('editorContent').hidden = false;
    render();
  } catch (error) {
    password = '';
    byId('password').value = '';
    byId('loginError').textContent = error.status === 401 ? 'That password is not correct.' : 'Could not connect to the editor.';
    byId('loginError').hidden = false;
    byId('status').textContent = 'Password required';
  }
};

byId('rotation').onchange = () => {
  data.rotation = byId('rotation').checked;
  if (!data.rotation) selected = data.active;
  render();
  save();
};
['motdName', 'lineOne', 'lineTwo'].forEach(id => byId(id).addEventListener('input', scheduleSave));
for (let index = 0; index < 2; index++) {
  [`color${index}`, `gradientStart${index}`, `gradientEnd${index}`].forEach(id => byId(id).addEventListener('input', scheduleSave));
  byId(`colorMode${index}`).onchange = () => {
    const gradient = byId(`colorMode${index}`).value === 'gradient';
    byId(`solidWrap${index}`).hidden = gradient;
    byId(`gradientWrap${index}`).hidden = !gradient;
    scheduleSave();
  };
}
byId('iconUpload').onchange = event => {
  const file = event.target.files[0];
  if (file) uploadIcon(file);
  event.target.value = '';
};
byId('clearIcon').onclick = clearIcon;
window.addEventListener('resize', () => data && updatePreview());

setInterval(async () => {
  if (!data?.rotation) return;
  try { data.active = (await request('/api/settings')).active; }
  catch { }
}, 8000);
