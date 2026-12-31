const { useState, useEffect, useRef, useMemo } = React;

const HISTORY_STORAGE_LIMIT = 50;
const HISTORY_PAGE_SIZE = 8;
const RESOLVE_TIMEOUT_MS = 30000;
const { releasesUrl: APP_INSTALL_URL } = window.SavewaveConfig;

// Official Phosphor Icons (Regular weight, bundled inline from @phosphor-icons/core — zero runtime fetches)
const PH_PATHS = {
  download: 'M224,144v64a8,8,0,0,1-8,8H40a8,8,0,0,1-8-8V144a8,8,0,0,1,16,0v56H208V144a8,8,0,0,1,16,0Zm-101.66,5.66a8,8,0,0,0,11.32,0l40-40a8,8,0,0,0-11.32-11.32L136,124.69V32a8,8,0,0,0-16,0v92.69L93.66,98.34a8,8,0,0,0-11.32,11.32Z',
  history: 'M136,80v43.47l36.12,21.67a8,8,0,0,1-8.24,13.72l-40-24A8,8,0,0,1,120,128V80a8,8,0,0,1,16,0Zm-8-48A95.44,95.44,0,0,0,60.08,60.15C52.81,67.51,46.35,74.59,40,82V64a8,8,0,0,0-16,0v40a8,8,0,0,0,8,8H72a8,8,0,0,0,0-16H49c7.15-8.42,14.27-16.35,22.39-24.57a80,80,0,1,1,1.66,114.75,8,8,0,1,0-11,11.64A96,96,0,1,0,128,32Z',
  settings: 'M128,80a48,48,0,1,0,48,48A48.05,48.05,0,0,0,128,80Zm0,80a32,32,0,1,1,32-32A32,32,0,0,1,128,160Zm109.94-52.79a8,8,0,0,0-3.89-5.4l-29.83-17-.12-33.62a8,8,0,0,0-2.83-6.08,111.91,111.91,0,0,0-36.72-20.67,8,8,0,0,0-6.46.59L128,41.85,97.88,25a8,8,0,0,0-6.47-.6A112.1,112.1,0,0,0,54.73,45.15a8,8,0,0,0-2.83,6.07l-.15,33.65-29.83,17a8,8,0,0,0-3.89,5.4,106.47,106.47,0,0,0,0,41.56,8,8,0,0,0,3.89,5.4l29.83,17,.12,33.62a8,8,0,0,0,2.83,6.08,111.91,111.91,0,0,0,36.72,20.67,8,8,0,0,0,6.46-.59L128,214.15,158.12,231a7.91,7.91,0,0,0,3.9,1,8.09,8.09,0,0,0,2.57-.42,112.1,112.1,0,0,0,36.68-20.73,8,8,0,0,0,2.83-6.07l.15-33.65,29.83-17a8,8,0,0,0,3.89-5.4A106.47,106.47,0,0,0,237.94,107.21Zm-15,34.91-28.57,16.25a8,8,0,0,0-3,3c-.58,1-1.19,2.06-1.81,3.06a7.94,7.94,0,0,0-1.22,4.21l-.15,32.25a95.89,95.89,0,0,1-25.37,14.3L134,199.13a8,8,0,0,0-3.91-1h-.19c-1.21,0-2.43,0-3.64,0a8.08,8.08,0,0,0-4.1,1l-28.84,16.1A96,96,0,0,1,67.88,201l-.11-32.2a8,8,0,0,0-1.22-4.22c-.62-1-1.23-2-1.8-3.06a8.09,8.09,0,0,0-3-3.06l-28.6-16.29a90.49,90.49,0,0,1,0-28.26L61.67,97.63a8,8,0,0,0,3-3c.58-1,1.19-2.06,1.81-3.06a7.94,7.94,0,0,0,1.22-4.21l.15-32.25a95.89,95.89,0,0,1,25.37-14.3L122,56.87a8,8,0,0,0,4.1,1c1.21,0,2.43,0,3.64,0a8.08,8.08,0,0,0,4.1-1l28.84-16.1A96,96,0,0,1,188.12,55l.11,32.2a8,8,0,0,0,1.22,4.22c.62,1,1.23,2,1.8,3.06a8.09,8.09,0,0,0,3,3.06l28.6,16.29A90.49,90.49,0,0,1,222.9,142.12Z',
  paste: 'M168,152a8,8,0,0,1-8,8H96a8,8,0,0,1,0-16h64A8,8,0,0,1,168,152Zm-8-40H96a8,8,0,0,0,0,16h64a8,8,0,0,0,0-16Zm56-64V216a16,16,0,0,1-16,16H56a16,16,0,0,1-16-16V48A16,16,0,0,1,56,32H92.26a47.92,47.92,0,0,1,71.48,0H200A16,16,0,0,1,216,48ZM96,64h64a32,32,0,0,0-64,0ZM200,48H173.25A47.93,47.93,0,0,1,176,64v8a8,8,0,0,1-8,8H88a8,8,0,0,1-8-8V64a47.93,47.93,0,0,1,2.75-16H56V216H200Z',
  x: 'M205.66,194.34a8,8,0,0,1-11.32,11.32L128,139.31,61.66,205.66a8,8,0,0,1-11.32-11.32L116.69,128,50.34,61.66A8,8,0,0,1,61.66,50.34L128,116.69l66.34-66.35a8,8,0,0,1,11.32,11.32L139.31,128Z',
  play: 'M232.4,114.49,88.32,26.35a16,16,0,0,0-16.2-.3A15.86,15.86,0,0,0,64,39.87V216.13A15.94,15.94,0,0,0,80,232a16.07,16.07,0,0,0,8.36-2.35L232.4,141.51a15.81,15.81,0,0,0,0-27ZM80,215.94V40l143.83,88Z',
  pause: 'M200,32H160a16,16,0,0,0-16,16V208a16,16,0,0,0,16,16h40a16,16,0,0,0,16-16V48A16,16,0,0,0,200,32Zm0,176H160V48h40ZM96,32H56A16,16,0,0,0,40,48V208a16,16,0,0,0,16,16H96a16,16,0,0,0,16-16V48A16,16,0,0,0,96,32Zm0,176H56V48H96Z',
  retry: 'M240,56v48a8,8,0,0,1-8,8H184a8,8,0,0,1,0-16H211.4L184.81,71.64l-.25-.24a80,80,0,1,0-1.67,114.78,8,8,0,0,1,11,11.63A95.44,95.44,0,0,1,128,224h-1.32A96,96,0,1,1,195.75,60L224,85.8V56a8,8,0,1,1,16,0Z',
  trash: 'M216,48H176V40a24,24,0,0,0-24-24H104A24,24,0,0,0,80,40v8H40a8,8,0,0,0,0,16h8V208a16,16,0,0,0,16,16H192a16,16,0,0,0,16-16V64h8a8,8,0,0,0,0-16ZM96,40a8,8,0,0,1,8-8h48a8,8,0,0,1,8,8v8H96Zm96,168H64V64H192ZM112,104v64a8,8,0,0,1-16,0V104a8,8,0,0,1,16,0Zm48,0v64a8,8,0,0,1-16,0V104a8,8,0,0,1,16,0Z',
  folder: 'M245,110.64A16,16,0,0,0,232,104H216V88a16,16,0,0,0-16-16H130.67L102.94,51.2a16.14,16.14,0,0,0-9.6-3.2H40A16,16,0,0,0,24,64V208h0a8,8,0,0,0,8,8H211.1a8,8,0,0,0,7.59-5.47l28.49-85.47A16.05,16.05,0,0,0,245,110.64ZM93.34,64,123.2,86.4A8,8,0,0,0,128,88h72v16H69.77a16,16,0,0,0-15.18,10.94L40,158.7V64Zm112,136H43.1l26.67-80H232Z',
  video: 'M251.77,73a8,8,0,0,0-8.21.39L208,97.05V72a16,16,0,0,0-16-16H32A16,16,0,0,0,16,72V184a16,16,0,0,0,16,16H192a16,16,0,0,0,16-16V159l35.56,23.71A8,8,0,0,0,248,184a8,8,0,0,0,8-8V80A8,8,0,0,0,251.77,73ZM192,184H32V72H192V184Zm48-22.95-32-21.33V116.28L240,95Z',
  audio: 'M210.3,56.34l-80-24A8,8,0,0,0,120,40V148.26A48,48,0,1,0,136,184V98.75l69.7,20.91A8,8,0,0,0,216,112V64A8,8,0,0,0,210.3,56.34ZM88,216a32,32,0,1,1,32-32A32,32,0,0,1,88,216ZM200,101.25l-64-19.2V50.75L200,70Z',
  file: 'M213.66,82.34l-56-56A8,8,0,0,0,152,24H56A16,16,0,0,0,40,40V216a16,16,0,0,0,16,16H200a16,16,0,0,0,16-16V88A8,8,0,0,0,213.66,82.34ZM160,51.31,188.69,80H160ZM200,216H56V40h88V88a8,8,0,0,0,8,8h48V216Zm-42.34-61.66a8,8,0,0,1,0,11.32l-24,24a8,8,0,0,1-11.32,0l-24-24a8,8,0,0,1,11.32-11.32L120,164.69V120a8,8,0,0,1,16,0v44.69l10.34-10.35A8,8,0,0,1,157.66,154.34Z',
  magnet: 'M207,50.25A87.46,87.46,0,0,0,144.6,24h-.33A87.48,87.48,0,0,0,82,49.81L20.61,112a16,16,0,0,0,.06,22.56l28.66,28.66a15.92,15.92,0,0,0,11.32,4.69h.09a16,16,0,0,0,11.36-4.82L133,100.69a16.08,16.08,0,0,1,22.41-.21,15.6,15.6,0,0,1,4.73,11.19,16.89,16.89,0,0,1-4.85,12L93,183.88a16,16,0,0,0-.17,22.79l28.66,28.66a16.06,16.06,0,0,0,22.52.12L205.81,175C240.26,140.5,240.79,84.56,207,50.25ZM60.65,151.89,32,123.24,55.8,99.12l28.52,28.52ZM132.79,224l-28.68-28.65,24.38-23.57L157,200.32Zm61.76-60.44-26.11,25.54L140,160.68l26.44-25.57.1-.09a33,33,0,0,0,9.57-23.5A31.44,31.44,0,0,0,166.47,89a32.2,32.2,0,0,0-44.9.5L95.49,116.18,67,87.74,93.35,61.09A71.51,71.51,0,0,1,144.27,40h.27a71.55,71.55,0,0,1,51.05,21.48C223.25,89.55,222.75,135.38,194.55,163.58Z',
  lightning: 'M215.79,118.17a8,8,0,0,0-5-5.66L153.18,90.9l14.66-73.33a8,8,0,0,0-13.69-7l-112,120a8,8,0,0,0,3,13l57.63,21.61L88.16,238.43a8,8,0,0,0,13.69,7l112-120A8,8,0,0,0,215.79,118.17ZM109.37,214l10.47-52.38a8,8,0,0,0-5-9.06L62,132.71l84.62-90.66L136.16,94.43a8,8,0,0,0,5,9.06l52.8,19.8Z',
  checkCircle: 'M173.66,98.34a8,8,0,0,1,0,11.32l-56,56a8,8,0,0,1-11.32,0l-24-24a8,8,0,0,1,11.32-11.32L112,148.69l50.34-50.35A8,8,0,0,1,173.66,98.34ZM232,128A104,104,0,1,1,128,24,104.11,104.11,0,0,1,232,128Zm-16,0a88,88,0,1,0-88,88A88.1,88.1,0,0,0,216,128Z',
  warning: 'M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216Zm-8-80V80a8,8,0,0,1,16,0v56a8,8,0,0,1-16,0Zm20,36a12,12,0,1,1-12-12A12,12,0,0,1,140,172Z',
  info: 'M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216Zm16-40a8,8,0,0,1-8,8,16,16,0,0,1-16-16V128a8,8,0,0,1,0-16,16,16,0,0,1,16,16v40A8,8,0,0,1,144,176ZM112,84a12,12,0,1,1,12,12A12,12,0,0,1,112,84Z',
  link: 'M240,88.23a54.43,54.43,0,0,1-16,37L189.25,160a54.27,54.27,0,0,1-38.63,16h-.05A54.63,54.63,0,0,1,96,119.84a8,8,0,0,1,16,.45A38.62,38.62,0,0,0,150.58,160h0a38.39,38.39,0,0,0,27.31-11.31l34.75-34.75a38.63,38.63,0,0,0-54.63-54.63l-11,11A8,8,0,0,1,135.7,59l11-11A54.65,54.65,0,0,1,224,48,54.86,54.86,0,0,1,240,88.23ZM109,185.66l-11,11A38.41,38.41,0,0,1,70.6,208h0a38.63,38.63,0,0,1-27.29-65.94L78,107.31A38.63,38.63,0,0,1,144,135.71a8,8,0,0,0,16,.45A54.86,54.86,0,0,0,144,96a54.65,54.65,0,0,0-77.27,0L32,130.75A54.62,54.62,0,0,0,70.56,224h0a54.28,54.28,0,0,0,38.64-16l11-11A8,8,0,0,0,109,185.66Z',
  stack: 'M230.91,172A8,8,0,0,1,228,182.91l-96,56a8,8,0,0,1-8.06,0l-96-56A8,8,0,0,1,36,169.09l92,53.65,92-53.65A8,8,0,0,1,230.91,172ZM220,121.09l-92,53.65L36,121.09A8,8,0,0,0,28,134.91l96,56a8,8,0,0,0,8.06,0l96-56A8,8,0,1,0,220,121.09ZM24,80a8,8,0,0,1,4-6.91l96-56a8,8,0,0,1,8.06,0l96,56a8,8,0,0,1,0,13.82l-96,56a8,8,0,0,1-8.06,0l-96-56A8,8,0,0,1,24,80Zm23.88,0L128,126.74,208.12,80,128,33.26Z',
  shield: 'M208,40H48A16,16,0,0,0,32,56v56c0,52.72,25.52,84.67,46.93,102.19,23.06,18.86,46,25.26,47,25.53a8,8,0,0,0,4.2,0c1-.27,23.91-6.67,47-25.53C198.48,196.67,224,164.72,224,112V56A16,16,0,0,0,208,40Zm0,72c0,37.07-13.66,67.16-40.6,89.42A129.3,129.3,0,0,1,128,223.62a128.25,128.25,0,0,1-38.92-21.81C61.82,179.51,48,149.3,48,112l0-56,160,0ZM82.34,141.66a8,8,0,0,1,11.32-11.32L112,148.69l50.34-50.35a8,8,0,0,1,11.32,11.32l-56,56a8,8,0,0,1-11.32,0Z',
  device: 'M176,16H80A24,24,0,0,0,56,40V216a24,24,0,0,0,24,24h96a24,24,0,0,0,24-24V40A24,24,0,0,0,176,16ZM72,64H184V192H72Zm8-32h96a8,8,0,0,1,8,8v8H72V40A8,8,0,0,1,80,32Zm96,192H80a8,8,0,0,1-8-8v-8H184v8A8,8,0,0,1,176,224Z',
  noAccount: 'M168,56a8,8,0,0,1,8-8h48a8,8,0,0,1,0,16H176A8,8,0,0,1,168,56Zm58.08,37.33a103.93,103.93,0,1,1-80.76-67.89,8,8,0,0,1-2.64,15.78A88.07,88.07,0,0,0,40,128a87.62,87.62,0,0,0,22.24,58.41A79.66,79.66,0,0,1,98.3,157.66a48,48,0,1,1,59.4,0,79.66,79.66,0,0,1,36.06,28.75A88,88,0,0,0,211,98.67a8,8,0,0,1,15.09-5.34ZM128,152a32,32,0,1,0-32-32A32,32,0,0,0,128,152Zm0,64a87.57,87.57,0,0,0,53.92-18.5,64,64,0,0,0-107.84,0A87.57,87.57,0,0,0,128,216Z',
  globe: 'M128,24h0A104,104,0,1,0,232,128,104.12,104.12,0,0,0,128,24Zm88,104a87.61,87.61,0,0,1-3.33,24H174.16a157.44,157.44,0,0,0,0-48h38.51A87.61,87.61,0,0,1,216,128ZM102,168H154a115.11,115.11,0,0,1-26,45A115.27,115.27,0,0,1,102,168Zm-3.9-16a140.84,140.84,0,0,1,0-48h59.88a140.84,140.84,0,0,1,0,48ZM40,128a87.61,87.61,0,0,1,3.33-24H81.84a157.44,157.44,0,0,0,0,48H43.33A87.61,87.61,0,0,1,40,128ZM154,88H102a115.11,115.11,0,0,1,26-45A115.27,115.27,0,0,1,154,88Zm52.33,0H170.71a135.28,135.28,0,0,0-22.3-45.6A88.29,88.29,0,0,1,206.37,88ZM107.59,42.4A135.28,135.28,0,0,0,85.29,88H49.63A88.29,88.29,0,0,1,107.59,42.4ZM49.63,168H85.29a135.28,135.28,0,0,0,22.3,45.6A88.29,88.29,0,0,1,49.63,168Zm98.78,45.6a135.28,135.28,0,0,0,22.3-45.6h35.66A88.29,88.29,0,0,1,148.41,213.6Z',
  refresh: 'M224,48V96a8,8,0,0,1-8,8H168a8,8,0,0,1,0-16h28.69L182.06,73.37a79.56,79.56,0,0,0-56.13-23.43h-.45A79.52,79.52,0,0,0,69.59,72.71,8,8,0,0,1,58.41,61.27a96,96,0,0,1,135,.79L208,76.69V48a8,8,0,0,1,16,0ZM186.41,183.29a80,80,0,0,1-112.47-.66L59.31,168H88a8,8,0,0,0,0-16H40a8,8,0,0,0-8,8v48a8,8,0,0,0,16,0V179.31l14.63,14.63A95.43,95.43,0,0,0,130,222.06h.53a95.36,95.36,0,0,0,67.07-27.33,8,8,0,0,0-11.18-11.44Z',
  wifi: 'M140,204a12,12,0,1,1-12-12A12,12,0,0,1,140,204ZM237.08,87A172,172,0,0,0,18.92,87,8,8,0,0,0,29.08,99.37a156,156,0,0,1,197.84,0A8,8,0,0,0,237.08,87ZM205,122.77a124,124,0,0,0-153.94,0A8,8,0,0,0,61,135.31a108,108,0,0,1,134.06,0,8,8,0,0,0,11.24-1.3A8,8,0,0,0,205,122.77Zm-32.26,35.76a76.05,76.05,0,0,0-89.42,0,8,8,0,0,0,9.42,12.94,60,60,0,0,1,70.58,0,8,8,0,1,0,9.42-12.94Z',
  copyright: 'M128,24A104,104,0,1,0,232,128,104.11,104.11,0,0,0,128,24Zm0,192a88,88,0,1,1,88-88A88.1,88.1,0,0,1,128,216ZM96,128a32,32,0,0,0,57.6,19.2,8,8,0,0,1,12.8,9.61,48,48,0,1,1,0-57.62,8,8,0,0,1-12.8,9.61A32,32,0,0,0,96,128Z',
  github: 'M208.31,75.68A59.78,59.78,0,0,0,202.93,28,8,8,0,0,0,196,24a59.75,59.75,0,0,0-48,24H124A59.75,59.75,0,0,0,76,24a8,8,0,0,0-6.93,4,59.78,59.78,0,0,0-5.38,47.68A58.14,58.14,0,0,0,56,104v8a56.06,56.06,0,0,0,48.44,55.47A39.8,39.8,0,0,0,96,192v8H72a24,24,0,0,1-24-24A40,40,0,0,0,8,136a8,8,0,0,0,0,16,24,24,0,0,1,24,24,40,40,0,0,0,40,40H96v16a8,8,0,0,0,16,0V192a24,24,0,0,1,48,0v40a8,8,0,0,0,16,0V192a39.8,39.8,0,0,0-8.44-24.53A56.06,56.06,0,0,0,216,112v-8A58.14,58.14,0,0,0,208.31,75.68ZM200,112a40,40,0,0,1-40,40H112a40,40,0,0,1-40-40v-8a41.74,41.74,0,0,1,6.9-22.48A8,8,0,0,0,80,73.83a43.81,43.81,0,0,1,.79-33.58,43.88,43.88,0,0,1,32.32,20.06A8,8,0,0,0,119.82,64h32.35a8,8,0,0,0,6.74-3.69,43.87,43.87,0,0,1,32.32-20.06A43.81,43.81,0,0,1,192,73.83a8.09,8.09,0,0,0,1,7.65A41.72,41.72,0,0,1,200,104Z',
  mail: 'M224,48H32a8,8,0,0,0-8,8V192a16,16,0,0,0,16,16H216a16,16,0,0,0,16-16V56A8,8,0,0,0,224,48ZM203.43,64,128,133.15,52.57,64ZM216,192H40V74.19l82.59,75.71a8,8,0,0,0,10.82,0L216,74.19V192Z',
  search: 'M229.66,218.34l-50.07-50.06a88.11,88.11,0,1,0-11.31,11.31l50.06,50.07a8,8,0,0,0,11.32-11.32ZM40,112a72,72,0,1,1,72,72A72.08,72.08,0,0,1,40,112Z',
  hourglass: 'M200,75.64V40a16,16,0,0,0-16-16H72A16,16,0,0,0,56,40V76a16.07,16.07,0,0,0,6.4,12.8L114.67,128,62.4,167.2A16.07,16.07,0,0,0,56,180v36a16,16,0,0,0,16,16H184a16,16,0,0,0,16-16V180.36a16.09,16.09,0,0,0-6.35-12.77L141.27,128l52.38-39.6A16.05,16.05,0,0,0,200,75.64ZM184,216H72V180l56-42,56,42.35Zm0-140.36L128,118,72,76V40H184Z',
  broadcast: 'M128,88a40,40,0,1,0,40,40A40,40,0,0,0,128,88Zm0,64a24,24,0,1,1,24-24A24,24,0,0,1,128,152Zm73.71,7.14a80,80,0,0,1-14.08,22.2,8,8,0,0,1-11.92-10.67,63.95,63.95,0,0,0,0-85.33,8,8,0,1,1,11.92-10.67,80.08,80.08,0,0,1,14.08,84.47ZM69,103.09a64,64,0,0,0,11.26,67.58,8,8,0,0,1-11.92,10.67,79.93,79.93,0,0,1,0-106.67A8,8,0,1,1,80.29,85.34,63.77,63.77,0,0,0,69,103.09ZM248,128a119.58,119.58,0,0,1-34.29,84,8,8,0,1,1-11.42-11.2,103.9,103.9,0,0,0,0-145.56A8,8,0,1,1,213.71,44,119.58,119.58,0,0,1,248,128ZM53.71,200.78A8,8,0,1,1,42.29,212a119.87,119.87,0,0,1,0-168,8,8,0,1,1,11.42,11.2,103.9,103.9,0,0,0,0,145.56Z',
  reddit: 'M248,104a32,32,0,0,0-52.94-24.19c-16.75-8.9-36.76-14.28-57.66-15.53l5.19-31.17,17.72,2.72a24,24,0,1,0,2.87-15.74l-26-4a8,8,0,0,0-9.11,6.59L121.2,64.16c-21.84.94-42.82,6.38-60.26,15.65a32,32,0,0,0-42.59,47.74A59,59,0,0,0,16,144c0,21.93,12,42.35,33.91,57.49C70.88,216,98.61,224,128,224s57.12-8,78.09-22.51C228,186.35,240,165.93,240,144a59,59,0,0,0-2.35-16.45A32.16,32.16,0,0,0,248,104ZM184,24a8,8,0,1,1-8,8A8,8,0,0,1,184,24Zm40.13,93.78a8,8,0,0,0-3.29,10A43.58,43.58,0,0,1,224,144c0,16.53-9.59,32.27-27,44.33C178.67,201,154.17,208,128,208s-50.67-7-69-19.67C41.59,176.27,32,160.53,32,144a43.75,43.75,0,0,1,3.14-16.17,8,8,0,0,0-3.27-10A16,16,0,1,1,52.94,94.59a8,8,0,0,0,10.45,2.23l.36-.22C81.45,85.9,104.25,80,128,80h0c23.73,0,46.53,5.9,64.23,16.6l.42.25a8,8,0,0,0,10.39-2.26,16,16,0,1,1,21.07,23.19ZM88,144a16,16,0,1,1,16-16A16,16,0,0,1,88,144Zm96-16a16,16,0,1,1-16-16A16,16,0,0,1,184,128Zm-16.93,44.25a8,8,0,0,1-3.32,10.82,76.18,76.18,0,0,1-71.5,0,8,8,0,1,1,7.5-14.14,60.18,60.18,0,0,0,56.5,0A8,8,0,0,1,167.07,172.25Z',
  check: 'M229.66,77.66l-128,128a8,8,0,0,1-11.32,0l-56-56a8,8,0,0,1,11.32-11.32L96,188.69,218.34,66.34a8,8,0,0,1,11.32,11.32Z',
  arrowDown: 'M205.66,149.66l-72,72a8,8,0,0,1-11.32,0l-72-72a8,8,0,0,1,11.32-11.32L120,196.69V40a8,8,0,0,1,16,0V196.69l58.34-58.35a8,8,0,0,1,11.32,11.32Z',
  caretDown: 'M213.66,101.66l-80,80a8,8,0,0,1-11.32,0l-80-80A8,8,0,0,1,53.66,90.34L128,164.69l74.34-74.35a8,8,0,0,1,11.32,11.32Z',
  caretUp: 'M213.66,165.66a8,8,0,0,1-11.32,0L128,91.31,53.66,165.66a8,8,0,0,1-11.32-11.32l80-80a8,8,0,0,1,11.32,0l80,80A8,8,0,0,1,213.66,165.66Z'
};

const PhIcon = ({ name, className = 'w-4 h-4' }) => {
  const path = PH_PATHS[name];
  if (!path) return null;
  return (
    <svg viewBox="0 0 256 256" fill="currentColor" className={`shrink-0 ${className}`} aria-hidden="true">
      <path d={path} />
    </svg>
  );
};

// Official brand/source logos + Phosphor type icons
const PlatformIcon = ({ name, className = 'w-5 h-5' }) => {
  switch (name) {
    case 'YOUTUBE':
      return (
        <svg className={`${className} text-red-500 shrink-0`} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z" />
        </svg>
      );
    case 'SPOTIFY':
      return (
        <svg className={`${className} text-emerald-400 shrink-0`} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M12 0C5.376 0 0 5.376 0 12s5.376 12 12 12 12-5.376 12-12S18.624 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-2.82-1.74-6.36-2.101-10.561-1.141-.418.122-.779-.179-.899-.539-.12-.421.18-.78.54-.9 4.56-1.021 8.52-.6 11.64 1.32.42.18.479.659.301 1.02zm1.44-3.3c-.301.42-.841.6-1.262.3-3.239-1.98-8.159-2.58-11.939-1.38-.479.12-1.02-.12-1.14-.6-.12-.48.12-1.021.6-1.141C9.6 9.9 15 10.561 18.72 12.84c.361.181.54.78.241 1.2zm.12-3.36C15.24 8.4 8.82 8.16 5.16 9.301c-.6.18-.1.2-1.02-.36-.18-.6.36-1.02 1.02-1.2 4.2-1.261 11.28-1.02 15.721 1.621.539.3.719 1.02.419 1.56-.299.421-1.02.599-1.559.3z" />
        </svg>
      );
    case 'INSTAGRAM':
      return (
        <svg className={`${className} text-pink-400 shrink-0`} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M12 2.163c3.204 0 3.584.012 4.85.07 3.252.148 4.771 1.691 4.919 4.919.058 1.265.069 1.645.069 4.849 0 3.205-.012 3.584-.069 4.849-.149 3.225-1.664 4.771-4.919 4.919-1.266.058-1.644.07-4.85.07-3.204 0-3.584-.012-4.849-.07-3.26-.149-4.771-1.699-4.919-4.92-.058-1.265-.07-1.644-.07-4.849 0-3.204.013-3.583.07-4.849.149-3.227 1.664-4.771 4.919-4.919 1.266-.057 1.645-.069 4.849-.069zM12 0C8.741 0 8.333.014 7.053.072 2.695.272.273 2.69.073 7.052.014 8.333 0 8.741 0 12c0 3.259.014 3.668.072 4.948.2 4.358 2.618 6.78 6.98 6.98 1.281.058 1.689.072 4.948.072 3.259 0 3.668-.014 4.948-.072 4.354-.2 6.782-2.618 6.979-6.98.059-1.28.073-1.689.073-4.948 0-3.259-.014-3.667-.072-4.947-.196-4.354-2.617-6.78-6.979-6.98C15.668.014 15.259 0 12 0zm0 5.838a6.162 6.162 0 100 12.324 6.162 6.162 0 000-12.324zM12 16a4 4 0 110-8 4 4 0 010 8zm6.406-11.845a1.44 1.44 0 100 2.881 1.44 1.44 0 000-2.881z" />
        </svg>
      );
    case 'TWITTER':
      return (
        <svg className={`${className} text-white shrink-0`} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M18.244 2.25h3.308l-7.227 8.26 8.502 11.24H16.17l-5.214-6.817L4.99 21.75H1.68l7.73-8.835L1.254 2.25H8.08l4.713 6.231zm-1.161 17.52h1.833L7.084 4.126H5.117z" />
        </svg>
      );
    case 'SOUNDCLOUD':
      return (
        <svg className={`${className} text-[#ff7800] shrink-0`} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M23.999 14.165c-.052 1.796-1.612 3.169-3.4 3.169h-8.18a.68.68 0 0 1-.675-.683V7.862a.747.747 0 0 1 .452-.724s.75-.513 2.333-.513a5.364 5.364 0 0 1 2.763.755 5.433 5.433 0 0 1 2.57 3.54c.282-.08.574-.121.868-.12.884 0 1.73.358 2.347.992s.948 1.49.922 2.373ZM10.721 8.421c.247 2.98.427 5.697 0 8.672a.264.264 0 0 1-.53 0c-.395-2.946-.22-5.718 0-8.672a.264.264 0 0 1 .53 0ZM9.072 9.448c.285 2.659.37 4.986-.006 7.655a.277.277 0 0 1-.55 0c-.331-2.63-.256-5.02 0-7.655a.277.277 0 0 1 .556 0Zm-1.663-.257c.27 2.726.39 5.171 0 7.904a.266.266 0 0 1-.532 0c-.38-2.69-.257-5.21 0-7.904a.266.266 0 0 1 .532 0Zm-1.647.77a26.108 26.108 0 0 1-.008 7.147.272.272 0 0 1-.542 0 27.955 27.955 0 0 1 0-7.147.275.275 0 0 1 .55 0Zm-1.67 1.769c.421 1.865.228 3.5-.029 5.388a.257.257 0 0 1-.514 0c-.21-1.858-.398-3.549 0-5.389a.272.272 0 0 1 .543 0Zm-1.655-.273c.388 1.897.26 3.508-.01 5.412-.026.28-.514.283-.54 0-.244-1.878-.347-3.54-.01-5.412a.283.283 0 0 1 .56 0Zm-1.668.911c.4 1.268.257 2.292-.026 3.572a.257.257 0 0 1-.514 0c-.241-1.262-.354-2.312-.023-3.572a.283.283 0 0 1 .563 0Z" />
        </svg>
      );
    case 'FACEBOOK':
      return (
        <svg className={`${className} text-blue-400 shrink-0`} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M24 12.073c0-6.627-5.373-12-12-12s-12 5.373-12 12c0 5.99 4.388 10.954 10.125 11.854v-8.385H7.078v-3.47h3.047V9.43c0-3.007 1.792-4.669 4.533-4.669 1.312 0 2.686.235 2.686.235v2.953H15.83c-1.491 0-1.956.925-1.956 1.874v2.25h3.328l-.532 3.47h-2.796v8.385C19.612 23.027 24 18.062 24 12.073z" />
        </svg>
      );
    case 'THREADS':
      return (
        <svg className={`${className} text-zinc-100 shrink-0`} viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
          <path d="M6.321 6.016c-.27-.18-1.166-.802-1.166-.802.756-1.081 1.753-1.502 3.132-1.502.975 0 1.803.327 2.394.948s.928 1.509 1.005 2.644q.492.207.905.484c1.109.745 1.719 1.86 1.719 3.137 0 2.716-2.226 5.075-6.256 5.075C4.594 16 1 13.987 1 7.994 1 2.034 4.482 0 8.044 0 9.69 0 13.55.243 15 5.036l-1.36.353C12.516 1.974 10.163 1.43 8.006 1.43c-3.565 0-5.582 2.171-5.582 6.79 0 4.143 2.254 6.343 5.63 6.343 2.777 0 4.847-1.443 4.847-3.556 0-1.438-1.208-2.127-1.27-2.127-.236 1.234-.868 3.31-3.644 3.31-1.618 0-3.013-1.118-3.013-2.582 0-2.09 1.984-2.847 3.55-2.847.586 0 1.294.04 1.663.114 0-.637-.54-1.728-1.9-1.728-1.25 0-1.566.405-1.967.868ZM8.716 8.19c-2.04 0-2.304.87-2.304 1.416 0 .878 1.043 1.168 1.6 1.168 1.02 0 2.067-.282 2.232-2.423a6.2 6.2 0 0 0-1.528-.161" />
        </svg>
      );
    case 'REDDIT':
      return <PhIcon name="reddit" className={`${className} text-[#ff5722]`} />;
    case 'TORRENT':
      return <PhIcon name="magnet" className={`${className} text-amber-400`} />;
    case 'STREAM':
      return <PhIcon name="broadcast" className={`${className} text-sky-400`} />;
    case 'DIRECT':
      return <PhIcon name="file" className={`${className} text-zinc-200`} />;
    case 'MULTI':
      return <PhIcon name="stack" className={`${className} text-[#f28b74]`} />;
    default:
      return <PhIcon name="globe" className={`${className} text-zinc-400`} />;
  }
};

function classifyLink(raw, isDesktop) {
  const trimmed = String(raw || '').trim();
  if (!trimmed) return null;
  if (isDesktop && window.SavewaveCore.isAria2Link?.(trimmed)) {
    return { key: 'TORRENT', name: 'Torrent', icon: 'TORRENT', isQueueOnly: true, isAudioOnly: false, isUnavailable: false, canChooseMode: false };
  }
  if (/^https?:\/\/(?:[\w-]+\.)?(?:reddit\.com|redd\.it)(?:\/|$)/i.test(trimmed)) {
    return { key: 'REDDIT', name: 'Reddit', icon: 'REDDIT', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
  }
  if (window.SavewaveCore.isStreamManifestUrl?.(trimmed)) {
    return { key: 'STREAM', name: 'Stream', icon: 'STREAM', isQueueOnly: true, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
  }
  const source = window.SavewaveCore.detectSource(trimmed);
  if (source === 'spotify') {
    return { key: 'SPOTIFY', name: 'Spotify', icon: 'SPOTIFY', isQueueOnly: false, isAudioOnly: true, isUnavailable: false, canChooseMode: false };
  }
  if (source === 'soundcloud') {
    return { key: 'SOUNDCLOUD', name: 'SoundCloud', icon: 'SOUNDCLOUD', isQueueOnly: false, isAudioOnly: true, isUnavailable: false, canChooseMode: false };
  }
  if (source === 'youtube') {
    return { key: 'YOUTUBE', name: 'YouTube', icon: 'YOUTUBE', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
  }
  if (source === 'instagram' && window.SavewaveCore.isSupportedInstagramReelUrl(trimmed)) {
    return { key: 'INSTAGRAM', name: 'Instagram Reel', icon: 'INSTAGRAM', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
  }
  if (source === 'instagram') {
    return { key: 'INSTAGRAM', name: 'Reels only', icon: 'INSTAGRAM', isQueueOnly: false, isAudioOnly: false, isUnavailable: true, canChooseMode: false };
  }
  if (source === 'facebook') {
    return { key: 'FACEBOOK', name: 'Facebook', icon: 'FACEBOOK', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
  }
  if (source === 'twitter') {
    return { key: 'TWITTER', name: 'X', icon: 'TWITTER', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
  }
  if (source === 'threads') {
    return { key: 'THREADS', name: 'Threads', icon: 'THREADS', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: false, isOriginalPost: true };
  }
  if (source === 'direct') {
    return { key: 'DIRECT', name: 'File', icon: 'DIRECT', isQueueOnly: isDesktop, isAudioOnly: false, isUnavailable: false, canChooseMode: false, isDirect: true };
  }
  return { key: 'WEB', name: 'Link', icon: 'WEB', isQueueOnly: false, isAudioOnly: false, isUnavailable: false, canChooseMode: true };
}

function splitInputLines(raw) {
  return String(raw || '')
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter((line) => line && !line.startsWith('#'));
}

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return null;
  if (bytes >= 1073741824) return `${(bytes / 1073741824).toFixed(2)} GiB`;
  if (bytes >= 1048576) return `${(bytes / 1048576).toFixed(1)} MiB`;
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KiB`;
  return `${bytes} B`;
}

// Accessible Modal Dialog
const BrutalistModal = ({ isOpen, title, message, onClose, primaryAction, secondaryAction }) => {
  const dialogRef = useRef(null);
  useEffect(() => {
    if (!isOpen) return;
    const previousFocus = document.activeElement;
    const dialog = dialogRef.current;
    dialog?.querySelector('button')?.focus();
    const trapFocus = (event) => {
      if (event.key !== 'Tab') return;
      const buttons = [...dialog.querySelectorAll('button:not(:disabled)')];
      if (!buttons.length) return;
      const first = buttons[0];
      const last = buttons[buttons.length - 1];
      if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
      else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
    };
    dialog?.addEventListener('keydown', trapFocus);
    return () => { dialog?.removeEventListener('keydown', trapFocus); previousFocus?.focus?.(); };
  }, [isOpen]);
  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm" role="presentation">
      <div ref={dialogRef} className="paper-dark-texture border-2 border-[#e03d27] p-6 max-w-md w-full shadow-2xl btn-chamfer animate-in fade-in zoom-in-95 duration-200" role="alertdialog" aria-modal="true" aria-labelledby="notice-title" aria-describedby="notice-message">
        <div className="flex items-center gap-2 mb-3">
          <PhIcon name="info" className="w-4 h-4 text-[#e03d27]" />
          <span id="notice-title" className="font-mono text-xs uppercase tracking-widest text-[#e03d27] font-bold">
            {title || 'NOTICE'}
          </span>
        </div>

        <p id="notice-message" className="text-sm text-zinc-200 leading-relaxed mb-6">
          {message}
        </p>

        <div className="modal-actions">
          {primaryAction && <button onClick={primaryAction.onClick} className="btn-chamfer font-mono text-xs uppercase font-bold bg-[#e03d27] text-white hover:bg-[#b82a17] py-3 px-4 border border-white/20 transition-all cursor-pointer">{primaryAction.label}</button>}
          {secondaryAction && <button onClick={secondaryAction.onClick} className="btn-chamfer font-mono text-xs uppercase font-bold bg-transparent text-white hover:bg-white/10 py-3 px-4 border border-white/30 transition-all cursor-pointer">{secondaryAction.label}</button>}
          <button onClick={onClose} className="btn-chamfer font-mono text-xs uppercase font-bold bg-[#202024] text-white hover:bg-[#2c2c31] py-3 px-4 border border-white/20 transition-all cursor-pointer">
            {primaryAction ? 'LATER' : 'OK'}
          </button>
        </div>
      </div>
    </div>
  );
};

// Reusable Action Button
const RigButton = ({ children, onClick, variant = 'primary', className = '', type = 'button', disabled = false, title, ariaLabel }) => {
  const baseStyle = 'btn-chamfer font-mono text-xs uppercase tracking-wider font-bold py-3 px-5 transition-all inline-flex items-center justify-center gap-2 cursor-pointer disabled:opacity-45 disabled:cursor-not-allowed';

  const variants = {
    primary: 'bg-[#0d0d0e] text-white hover:bg-[#1a1a1d] border border-black/20',
    red: 'bg-[#e03d27] text-white hover:bg-[#c8331e] border border-white/15',
    outline: 'bg-white/[0.03] text-zinc-100 border border-white/20 hover:bg-white/10',
    ghost: 'bg-transparent text-zinc-300 border border-transparent hover:bg-white/10 hover:text-white'
  };

  return (
    <button
      type={type}
      onClick={onClick}
      disabled={disabled}
      title={title}
      aria-label={ariaLabel}
      className={`${baseStyle} ${variants[variant] || variants.primary} ${className}`}
    >
      {children}
    </button>
  );
};

const RigCard = ({ children, className = '' }) => (
  <div className={`paper-dark-texture border border-white/10 p-5 md:p-7 shadow-2xl relative overflow-hidden ${className}`}>
    {children}
  </div>
);

function createHistoryEntry(mediaInfo, mode, filename) {
  const now = Date.now();
  return {
    id: `${now}-${Math.random().toString(36).slice(2, 8)}`,
    title: mediaInfo.title,
    uploader: mediaInfo.creator || mediaInfo.uploader,
    platform: typeof mediaInfo.platform === 'string' ? mediaInfo.platform : 'unknown',
    thumbnail: mediaInfo.thumbnail || null,
    mode: mediaInfo.type || mode,
    timestamp: now,
    filename
  };
}

const SUPPORTED_PLATFORMS_BASE = [
  { key: 'YOUTUBE', label: 'YouTube', tag: 'Video · Audio' },
  { key: 'SPOTIFY', label: 'Spotify', tag: 'Auto Audio' },
  { key: 'SOUNDCLOUD', label: 'SoundCloud', tag: 'Audio' },
  { key: 'REDDIT', label: 'Reddit', tag: 'Video · Audio' },
  { key: 'INSTAGRAM', label: 'Instagram', tag: 'Reels' },
  { key: 'TWITTER', label: 'X', tag: 'Clips' },
  { key: 'FACEBOOK', label: 'Facebook', tag: 'Videos' },
  { key: 'THREADS', label: 'Threads', tag: 'Posts' },
  { key: 'DIRECT', label: 'Files & Cloud', tag: 'Drive · Docs · Dropbox · ROMs' },
  { key: 'STREAM', label: 'Streams', tag: 'M3U8 · MPD' }
];

const SavewaveApp = () => {
  const [appVersion, setAppVersion] = useState(window.SavewaveConfig.version);
  const [activeTab, setActiveTab] = useState('downloader');
  const [inputText, setInputText] = useState('');
  const [mode, setMode] = useState('video');
  const [loading, setLoading] = useState(false);
  const [resolveProgress, setResolveProgress] = useState(0);
  const [downloading, setDownloading] = useState(false);
  const [downloadProgress, setDownloadProgress] = useState(0);
  const [downloadMeta, setDownloadMeta] = useState({ speed: null, eta: null });
  const [activeJobId, setActiveJobId] = useState(null);
  const [mediaInfo, setMediaInfo] = useState(null);
  const [resolvedInput, setResolvedInput] = useState(null);
  const [clientHistory, setClientHistory] = useState([]);
  const [visibleHistoryCount, setVisibleHistoryCount] = useState(HISTORY_PAGE_SIZE);
  const [queueData, setQueueData] = useState({ version: 1, maxConcurrent: 2, items: [] });
  const [queueBusy, setQueueBusy] = useState(false);
  const [scanningPage, setScanningPage] = useState(false);
  const [showSupported, setShowSupported] = useState(false);
  const engineRef = useRef(window.SavewaveCore.createMediaEngine());
  const [engineStatus, setEngineStatus] = useState({ state: 'checking', platform: 'web', version: null });
  const updateCheckInFlightRef = useRef(false);
  const lastUpdateCheckAtRef = useRef(0);
  const [updatingYtDlp, setUpdatingYtDlp] = useState(false);
  const [desktopSettings, setDesktopSettings] = useState({
    autoUpdate: true,
    downloadDir: null,
    defaultMode: 'video',
    concurrentFragments: 4,
    maxHistoryItems: 100,
    onboardingCompleted: true
  });
  const [downloadDirInput, setDownloadDirInput] = useState('');
  const [updateStatusText, setUpdateStatusText] = useState('');
  const [aria2Copied, setAria2Copied] = useState(false);
  const [updateInfo, setUpdateInfo] = useState(null);
  const [installingUpdate, setInstallingUpdate] = useState(false);
  const [updateProgress, setUpdateProgress] = useState(null);
  const [updateError, setUpdateError] = useState(null);
  const desktopSettingsRef = useRef(desktopSettings);
  useEffect(() => { desktopSettingsRef.current = desktopSettings; }, [desktopSettings]);
  const activeJobRef = useRef(null);
  const lastEngineCheckRef = useRef(0);
  const engineRetryCountRef = useRef(0);
  const [modalConfig, setModalConfig] = useState({ isOpen: false, title: '', message: '', primaryAction: null, secondaryAction: null });
  const mainContentRef = useRef(null);
  const textareaRef = useRef(null);
  const resolveRequestRef = useRef(null);
  const downloadRequestRef = useRef(null);

  const isDesktop = engineStatus.platform === 'desktop';

  // Smart live classification for single vs multi-link input
  const inputLines = useMemo(() => splitInputLines(inputText), [inputText]);
  const isMultiLink = isDesktop && inputLines.length > 1;
  const singleUrl = !isMultiLink && inputLines.length === 1 ? inputLines[0] : '';
  const platformInfo = useMemo(() => {
    if (isMultiLink) return { key: 'MULTI', name: `${inputLines.length} links`, icon: 'MULTI', isMulti: true, isQueueOnly: true, canChooseMode: false };
    return singleUrl ? classifyLink(singleUrl, isDesktop) : null;
  }, [isMultiLink, inputLines.length, singleUrl, isDesktop]);

  const multiSummary = useMemo(() => {
    if (!isMultiLink) return [];
    const counts = new Map();
    inputLines.forEach((line) => {
      const info = classifyLink(line, isDesktop);
      if (!info) return;
      const existing = counts.get(info.key);
      if (existing) existing.count += 1;
      else counts.set(info.key, { key: info.key, icon: info.icon, name: info.name, count: 1 });
    });
    return [...counts.values()];
  }, [isMultiLink, inputLines, isDesktop]);

  const showModeToggle = Boolean(
    !isMultiLink
    && platformInfo
    && platformInfo.canChooseMode
    && !platformInfo.isUnavailable
    && !platformInfo.isAudioOnly
    && !platformInfo.isDirect
    && !(platformInfo.isQueueOnly && platformInfo.key !== 'STREAM')
    && mediaInfo?.type !== 'image'
  );

  const activeQueueCount = queueData.items.filter((item) => item.state === 'queued' || item.state === 'active' || item.state === 'verifying').length;
  const hasClearableQueue = queueData.items.some((i) => i.state === 'done' || i.state === 'cancelled');

  // Auto-size textarea smoothly (1 line when single link, expands for multi-line pastes)
  useEffect(() => {
    const el = textareaRef.current;
    if (!el) return;
    el.style.height = 'auto';
    const nextH = isMultiLink || inputText.includes('\n') ? Math.min(Math.max(el.scrollHeight, 84), 196) : 44;
    el.style.height = `${nextH}px`;
  }, [inputText, isMultiLink]);

  useEffect(() => () => {
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    if (downloadRequestRef.current) downloadRequestRef.current.abort();
    if (activeJobRef.current) engineRef.current.cancelDownload(activeJobRef.current).catch(() => {});
  }, []);

  const checkEngine = async (force = false) => {
    const now = Date.now();
    if (!force && now - lastEngineCheckRef.current < 30000) return;
    lastEngineCheckRef.current = now;
    setEngineStatus((current) => ({ ...current, state: 'checking' }));
    let timeoutId;
    try {
      const status = await Promise.race([
        engineRef.current.getEngineStatus(),
        new Promise((_, reject) => { timeoutId = setTimeout(() => reject(new Error('Engine status check timed out.')), 12000); })
      ]);
      setEngineStatus({ state: status.available ? 'ready' : status.initializing ? 'checking' : 'missing', platform: engineRef.current.getPlatform(), ...status });
      if (status.available) engineRetryCountRef.current = 0;
    } catch (error) {
      setEngineStatus({ state: 'missing', platform: engineRef.current.getPlatform(), version: null, error: error?.message || 'Engine status check failed.' });
    } finally {
      clearTimeout(timeoutId);
    }
  };

  useEffect(() => {
    checkEngine(true);
    const engine = engineRef.current;
    const desktopRuntime = engine.getPlatform() === 'desktop';
    const unlisteners = [];

    if (desktopRuntime && engine.getAppVersion) {
      engine.getAppVersion().then((v) => { if (v) setAppVersion(v); }).catch(() => {});
      engine.getSettings?.().then((s) => {
        if (s) {
          setDesktopSettings(s);
          setDownloadDirInput(s.downloadDir || '');
          if (s.defaultMode === 'audio' || s.defaultMode === 'video') setMode(s.defaultMode);
        }
      }).catch(() => {});
      engine.getCachedUpdate?.().then((cached) => { if (cached) setUpdateInfo(cached); }).catch(() => {});
      engine.queueList?.().then((q) => { if (q) setQueueData(q); }).catch(() => {});

      const addListener = (eventName, cb) => {
        if (!engine.listenEvent) return;
        engine.listenEvent(eventName, cb).then((unlisten) => { unlisteners.push(unlisten); }).catch(() => {});
      };

      addListener('settings-changed', (next) => { if (next) setDesktopSettings(next); });
      addListener('queue-updated', (next) => { if (next && Array.isArray(next.items)) setQueueData(next); });
      addListener('update-checking', (active) => { setUpdatingYtDlp(Boolean(active)); });
      addListener('update-checked', (info) => { if (info) { setUpdateInfo(info); setUpdateError(null); } });
      addListener('update-available', (info) => {
        if (!info) return;
        setUpdateInfo(info);
        if (info.updateAvailable && !desktopSettingsRef.current.autoUpdate) {
          setModalConfig({
            isOpen: true,
            title: `UPDATE ${info.latestVersion} AVAILABLE`,
            message: `${info.notes || 'A new version of Savewave is ready.'} Install over this app to preserve your downloads.`,
            primaryAction: {
              label: 'INSTALL UPDATE',
              onClick: () => {
                setModalConfig((prev) => ({ ...prev, isOpen: false }));
                engine.downloadAndInstallUpdate(info).catch((err) => {
                  setUpdateError(String(err));
                  window.SavewaveCore.openExternal(info.downloadUrl || info.releaseUrl);
                });
              }
            },
            secondaryAction: { label: 'RELEASE NOTES', onClick: () => window.SavewaveCore.openExternal(info.releaseUrl) }
          });
        }
      });
      addListener('update-installing', (active) => {
        const next = Boolean(active);
        setInstallingUpdate(next);
        if (next) {
          setUpdateError(null);
          setUpdateProgress((prev) => prev || { stage: 'downloading', downloadedBytes: 0, totalBytes: 0, percent: 0 });
        } else {
          setUpdateProgress(null);
        }
      });
      addListener('update-progress', (prog) => { if (prog) { setInstallingUpdate(true); setUpdateProgress(prog); } });
      addListener('update-error', (err) => { setInstallingUpdate(false); setUpdateProgress(null); setUpdateError(String(err || 'Update failed')); });
    } else {
      engine.getReleaseInfo().then((release) => {
        if (!release?.updateAvailable) return;
        setModalConfig({
          isOpen: true,
          title: `UPDATE ${release.version} AVAILABLE`,
          message: `${release.summary} Android will ask you to confirm installation. Install over this app to preserve its data; do not uninstall first.`,
          primaryAction: { label: 'GET ANDROID UPDATE', onClick: () => window.SavewaveCore.openExternal(release.downloadUrl) },
          secondaryAction: { label: 'RELEASE NOTES', onClick: () => window.SavewaveCore.openExternal(release.changelogUrl) }
        });
      }).catch(() => {});
    }

    const handleVisibility = () => {
      document.documentElement.classList.toggle('app-backgrounded', document.hidden);
      if (!document.hidden) checkEngine();
    };
    handleVisibility();
    document.addEventListener('visibilitychange', handleVisibility);
    return () => {
      document.removeEventListener('visibilitychange', handleVisibility);
      unlisteners.forEach((fn) => fn());
    };
  }, []);

  const updateDesktopSetting = async (patch) => {
    const engine = engineRef.current;
    if (!engine?.saveSettings) return;
    const prev = desktopSettings;
    const next = { ...desktopSettings, ...patch };
    setDesktopSettings(next);
    try {
      const saved = await engine.saveSettings(next);
      setDesktopSettings(saved);
    } catch (err) {
      setDesktopSettings(prev);
      showAlert(`Could not save setting: ${err?.message || err}`, 'SETTINGS');
    }
  };

  useEffect(() => {
    if (engineStatus.state === 'ready' || engineStatus.platform === 'web') return undefined;
    const delay = engineStatus.state === 'checking' ? 800 : 2500;
    if (engineStatus.state === 'missing' && engineRetryCountRef.current >= 5) return undefined;
    let timer = null;
    const stop = () => { if (timer !== null) { clearInterval(timer); timer = null; } };
    const start = () => {
      if (document.hidden || timer !== null) return;
      timer = setInterval(() => {
        if (document.hidden) { stop(); return; }
        if (engineStatus.state === 'missing') engineRetryCountRef.current += 1;
        if (engineStatus.state === 'missing' && engineRetryCountRef.current > 5) { stop(); return; }
        checkEngine(true);
      }, delay);
    };
    const onVisibility = () => { if (document.hidden) stop(); else start(); };
    start();
    document.addEventListener('visibilitychange', onVisibility);
    return () => { stop(); document.removeEventListener('visibilitychange', onVisibility); };
  }, [engineStatus.state, engineStatus.platform]);

  const navigateToTab = (tabName) => {
    setActiveTab(tabName);
    if (tabName === 'history') setVisibleHistoryCount(HISTORY_PAGE_SIZE);
    if (tabName === 'privacy') checkEngine(true);
    if (mainContentRef.current) {
      const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      mainContentRef.current.scrollIntoView({ behavior: reducedMotion ? 'auto' : 'smooth' });
    }
  };

  const runQueueAction = async (action, id) => {
    const engine = engineRef.current;
    const fn = action === 'pause' ? engine.queuePause
      : action === 'resume' ? engine.queueResume
      : action === 'retry' ? engine.queueRetry
      : action === 'remove' ? engine.queueRemove
      : action === 'clear' ? engine.queueClearCompleted
      : null;
    if (!fn) return;
    try {
      const next = id !== undefined ? await fn.call(engine, id) : await fn.call(engine);
      if (next && Array.isArray(next.items)) setQueueData(next);
    } catch (err) {
      showAlert(err?.message || 'Queue action failed.', 'DOWNLOADS');
    }
  };

  const showAlert = (message, title = 'NOTICE') => {
    setModalConfig({ isOpen: true, title, message, primaryAction: null, secondaryAction: null });
  };

  const closeModal = () => setModalConfig((prev) => ({ ...prev, isOpen: false }));

  useEffect(() => {
    const onKeyDown = (e) => { if (e.key === 'Escape' && modalConfig.isOpen) closeModal(); };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [modalConfig.isOpen]);

  const handleClipboardPaste = async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (text && text.trim()) handleInputChange(text.trim());
    } catch {
      showAlert('Clipboard access was denied. Paste manually with Ctrl+V.', 'CLIPBOARD');
    }
  };

  const effectiveHistoryLimit = isDesktop
    ? Math.max(20, Math.min(500, Number(desktopSettings.maxHistoryItems) || 100))
    : HISTORY_STORAGE_LIMIT;

  useEffect(() => {
    window.SavewaveCore.listHistory().then((stored) => {
      if (Array.isArray(stored)) setClientHistory(stored.slice(0, effectiveHistoryLimit));
    }).catch(() => {});
  }, [effectiveHistoryLimit]);

  const saveToLocalHistory = (item) => {
    try {
      setClientHistory((current) => [item, ...current].slice(0, effectiveHistoryLimit));
      window.SavewaveCore.addHistory({
        id: item.id,
        title: item.title,
        platform: item.platform || 'unknown',
        thumbnail: item.thumbnail || null,
        mediaType: item.mode || 'video',
        timestamp: Date.now(),
        localReference: item.filename || undefined
      }).catch(() => {});
    } catch (_error) {
      // Best-effort history recording.
    }
  };

  const clearLocalHistory = () => {
    setClientHistory([]);
    window.SavewaveCore.clearHistory().catch(() => {});
    setVisibleHistoryCount(HISTORY_PAGE_SIZE);
  };

  const clearInput = () => {
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    setInputText('');
    setMediaInfo(null);
    setResolvedInput(null);
  };

  const handleInputChange = (val) => {
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    setInputText(val);
    setMediaInfo(null);
    setResolvedInput(null);
    const lines = splitInputLines(val);
    if (lines.length === 1) {
      const info = classifyLink(lines[0], isDesktop);
      if (info?.isAudioOnly) setMode('audio');
      else if (info?.key === 'INSTAGRAM' || info?.isOriginalPost) setMode('video');
    }
  };

  const promptSiteLogin = (siteSource, retryFn) => {
    const labelMap = { instagram: 'Instagram', twitter: 'X / Twitter', facebook: 'Facebook' };
    const siteName = labelMap[siteSource] || 'This site';
    setModalConfig({
      isOpen: true,
      title: `${siteName.toUpperCase()} LOGIN`,
      message: `${siteName} requires login for this link. Sign in once — your session stays only on your device.`,
      primaryAction: {
        label: `SIGN IN`,
        onClick: async () => {
          closeModal();
          try {
            const authFn = engineRef.current?.authenticateSite
              ? () => engineRef.current.authenticateSite(siteSource)
              : () => engineRef.current.authenticateInstagram();
            const authed = await authFn();
            if (authed) setTimeout(() => retryFn(), 300);
            else showAlert(`${siteName} login was cancelled.`, 'LOGIN CANCELLED');
          } catch {
            showAlert(`Failed to complete ${siteName} login.`, 'LOGIN FAILED');
          }
        }
      },
      secondaryAction: { label: 'CANCEL', onClick: closeModal }
    });
  };

  const handleModeChange = (nextMode) => {
    if (mode === nextMode) return;
    setMode(nextMode);
    setMediaInfo(null);
    setResolvedInput(null);
  };

  const handleInputKeyDown = (e) => {
    if (e.key !== 'Enter') return;
    if (isMultiLink) {
      if (e.ctrlKey || e.metaKey) {
        e.preventDefault();
        handleSubmit();
      }
      return;
    }
    if (!e.shiftKey) {
      e.preventDefault();
      handleSubmit();
    }
  };

  const handleScanPageLinks = async () => {
    if (!isDesktop || !singleUrl || scanningPage || queueBusy) return;
    if (typeof engineRef.current?.queueScanPageLinks !== 'function') return;
    setScanningPage(true);
    try {
      const found = await engineRef.current.queueScanPageLinks(singleUrl);
      if (!found?.length) {
        showAlert('No direct downloadable links found on that page.', 'SCAN');
        return;
      }
      setInputText(found.join('\n'));
      showAlert(`Found ${found.length} downloadable link(s). Review and click Download.`, 'SCAN');
    } catch (err) {
      showAlert(err?.message || 'Could not scan links on that webpage.', 'SCAN');
    } finally {
      setScanningPage(false);
    }
  };

  // Unified smart submit: multi-link / direct / torrent -> queue immediately; single media -> preview
  const handleSubmit = async (e) => {
    if (e) e.preventDefault();
    if (!inputLines.length || loading || updatingYtDlp || queueBusy) return;

    const shouldQueue = isDesktop
      && Boolean(engineRef.current?.queueAddBatch)
      && (isMultiLink || platformInfo?.isQueueOnly);

    if (shouldQueue) {
      setQueueBusy(true);
      try {
        // Multi-link always uses smart per-link defaults ('video' fallback; backend forces Audio for Spotify/SoundCloud).
        const submitMode = isMultiLink ? 'video' : (platformInfo?.isAudioOnly ? 'audio' : mode);
        const res = await engineRef.current.queueAddBatch(inputLines.join('\n'), submitMode);
        if (res?.queue) setQueueData(res.queue);
        if (res?.added > 0) clearInput();
        if (res?.rejected?.length) {
          showAlert(`Added ${res.added}. Skipped ${res.rejected.length} unsupported item(s).`, 'DOWNLOADS');
        }
      } catch (err) {
        showAlert(err?.message || 'Could not start download.', 'DOWNLOADS');
      } finally {
        setQueueBusy(false);
      }
      return;
    }

    const requestedUrl = singleUrl;
    const requestedMode = platformInfo?.isAudioOnly ? 'audio' : mode;
    if (!requestedUrl) return;
    if (window.SavewaveCore.isUnavailableSource(window.SavewaveCore.detectSource(requestedUrl), requestedUrl)) {
      showAlert('This source is not currently supported by Savewave.', 'UNAVAILABLE');
      return;
    }
    if (engineStatus.state !== 'ready') {
      showAlert('The local media engine is unavailable.', 'ENGINE');
      return;
    }
    if (resolveRequestRef.current) resolveRequestRef.current.abort();
    setLoading(true);
    setResolveProgress(14);
    setMediaInfo(null);
    const controller = new AbortController();
    resolveRequestRef.current = controller;
    const timeout = setTimeout(() => controller.abort(), RESOLVE_TIMEOUT_MS);
    const progressTimer = setInterval(() => {
      if (document.hidden) return;
      setResolveProgress((value) => Math.min(value + Math.max(2, (88 - value) * 0.12), 88));
    }, 350);

    try {
      const data = await window.SavewaveCore.withAbort(
        engineRef.current.resolveMedia(requestedUrl, requestedMode),
        controller.signal
      );
      if (controller.signal.aborted || resolveRequestRef.current !== controller) return;
      const applyResolvedMedia = (resolved) => {
        setMediaInfo(resolved);
        setResolvedInput({ url: requestedUrl, mode: requestedMode });
      };
      if (data.selectionRequired && data.matchOptions?.length === 2) {
        const remembered = window.SavewaveCore.recallSpotifyChoice(requestedUrl, data.matchOptions);
        const describe = (option, index) => `${index + 1}. ${option.title} - ${option.creator}${option.duration ? ` (${Math.floor(option.duration / 60)}:${String(Math.round(option.duration % 60)).padStart(2, '0')})` : ''}`;
        const choose = (option) => {
          window.SavewaveCore.rememberSpotifyChoice(requestedUrl, option.sourceUrl);
          applyResolvedMedia({ ...data, selectionRequired: false, matchOptions: [], sourceUrl: option.sourceUrl, qualityLabel: 'Selected match' });
          closeModal();
        };
        if (remembered) {
          applyResolvedMedia({ ...data, selectionRequired: false, matchOptions: [], sourceUrl: remembered.sourceUrl, qualityLabel: 'Saved match' });
        } else {
          setModalConfig({
            isOpen: true,
            title: 'PICK MATCH',
            message: data.matchOptions.map(describe).join('  •  '),
            primaryAction: { label: 'OPTION 1', onClick: () => choose(data.matchOptions[0]) },
            secondaryAction: { label: 'OPTION 2', onClick: () => choose(data.matchOptions[1]) }
          });
        }
      } else {
        applyResolvedMedia(data);
      }
      setResolveProgress(100);
    } catch (err) {
      if (controller.signal.aborted && resolveRequestRef.current !== controller) return;
      const normalized = window.SavewaveCore.normalizeError(err);
      const detectedSite = window.SavewaveCore.detectSource(requestedUrl);
      if (
        normalized.code === 'AUTH_REQUIRED'
        && ['instagram', 'twitter', 'facebook'].includes(detectedSite)
        && (engineRef.current?.authenticateSite || engineRef.current?.authenticateInstagram)
      ) {
        promptSiteLogin(detectedSite, () => handleSubmit());
        return;
      }
      const message = controller.signal.aborted || (err && err.name === 'AbortError')
        ? 'Timed out. Try again in a moment.'
        : normalized.message;
      showAlert(message, normalized.code === 'MATCH_CONFIDENCE_LOW' ? 'MATCH UNCLEAR' : 'COULD NOT LOAD');
    } finally {
      clearTimeout(timeout);
      clearInterval(progressTimer);
      if (resolveRequestRef.current === controller) {
        resolveRequestRef.current = null;
        setTimeout(() => { setLoading(false); setResolveProgress(0); }, 250);
      }
    }
  };

  const startNativeDownload = async () => {
    if (!mediaInfo || !resolvedInput || mediaInfo.selectionRequired || downloading || updatingYtDlp) return;
    const requestedMode = platformInfo?.isAudioOnly ? 'audio' : mode;
    if (resolvedInput.url !== singleUrl || resolvedInput.mode !== requestedMode) {
      setMediaInfo(null);
      setResolvedInput(null);
      showAlert('Link or format changed. Preview it again first.', 'EXPIRED');
      return;
    }

    setDownloading(true);
    setDownloadProgress(10);

    const controller = new AbortController();
    downloadRequestRef.current = controller;
    try {
      const completed = await window.SavewaveCore.runDownload({
        engine: engineRef.current,
        media: mediaInfo,
        originalUrl: resolvedInput.url,
        mode: requestedMode,
        signal: controller.signal,
        pollIntervalMs: document.hidden ? 2000 : 750,
        onProgress: (progress) => {
          if (Number.isFinite(progress.percent)) setDownloadProgress(progress.percent);
          if (progress.speed || progress.eta) setDownloadMeta({ speed: progress.speed || null, eta: progress.eta || null });
        },
        onJobChange: (jobId) => { activeJobRef.current = jobId; setActiveJobId(jobId); }
      });
      setDownloadProgress(100);
      saveToLocalHistory(createHistoryEntry(mediaInfo, requestedMode, completed.filename));
      const savedCount = completed.filenames?.length || 1;
      const completionMessage = savedCount > 1
        ? `${savedCount} items saved to Downloads.`
        : `${completed.filename || mediaInfo.title} saved to Downloads.`;
      setModalConfig({
        isOpen: true,
        title: 'SAVED',
        message: completionMessage,
        primaryAction: engineRef.current?.openDownloadsFolder
          ? { label: 'OPEN FOLDER', onClick: () => { engineRef.current.openDownloadsFolder().catch(() => {}); closeModal(); } }
          : null,
        secondaryAction: null
      });
    } catch (error) {
      const normalized = window.SavewaveCore.normalizeError(error);
      const detectedSite = mediaInfo?.platform || window.SavewaveCore.detectSource(resolvedInput.url);
      if (
        normalized.code === 'AUTH_REQUIRED'
        && ['instagram', 'twitter', 'facebook'].includes(detectedSite)
        && (engineRef.current?.authenticateSite || engineRef.current?.authenticateInstagram)
      ) {
        promptSiteLogin(detectedSite, () => startNativeDownload());
        return;
      }
      const message = error.name === 'AbortError'
        ? 'Cancelled.'
        : (error.message && error.message !== error.code ? error.message : normalized.message);
      showAlert(message, 'DOWNLOAD ERROR');
    } finally {
      downloadRequestRef.current = null;
      activeJobRef.current = null;
      setActiveJobId(null);
      setTimeout(() => { setDownloading(false); setDownloadProgress(0); setDownloadMeta({ speed: null, eta: null }); }, 450);
    }
  };

  const cancelDownload = () => { downloadRequestRef.current?.abort(); };

  const supportedList = isDesktop
    ? [...SUPPORTED_PLATFORMS_BASE, { key: 'TORRENT', label: 'Torrents', tag: 'Magnet · .torrent' }]
    : SUPPORTED_PLATFORMS_BASE;

  const primaryBtnDisabled = loading || updatingYtDlp || queueBusy || engineStatus.state !== 'ready' || !inputLines.length || Boolean(platformInfo?.isUnavailable);

  return (
    <div className="relative z-10 min-h-screen flex flex-col justify-between">
      <div className="rig-scanlines-bg"></div>

      <BrutalistModal
        isOpen={modalConfig.isOpen}
        title={modalConfig.title}
        message={modalConfig.message}
        primaryAction={modalConfig.primaryAction}
        secondaryAction={modalConfig.secondaryAction}
        onClose={closeModal}
      />

      {/* Top Navbar — 3 crisp icon-first tabs */}
      <nav className="relative z-20 border-b border-black/20 px-4 sm:px-6 lg:px-10 xl:px-12 py-3.5 md:py-4 w-full">
        <div className="sw-shell-inner flex items-center justify-between gap-4 w-full">
          <div className="flex items-center gap-2.5 shrink-0">
            <img src="savewave-dark.png" className="w-8 h-8 squircle-logo" alt="Savewave" width="32" height="32" decoding="async" />
            <span className="font-bold tracking-tighter text-lg text-white">SAVEWAVE</span>
          </div>

          <div className="hidden md:flex items-center gap-2">
            {[
              { id: 'downloader', label: 'Save', icon: 'download', badge: isDesktop && activeQueueCount > 0 ? activeQueueCount : 0 },
              { id: 'history', label: 'History', icon: 'history', badge: 0 },
              { id: 'privacy', label: 'Settings', icon: 'settings', badge: 0 }
            ].map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => navigateToTab(tab.id)}
                className={`sw-nav-pill ${activeTab === tab.id ? 'is-active' : ''}`}
                aria-current={activeTab === tab.id ? 'page' : undefined}
              >
                <PhIcon name={tab.icon} className="w-4 h-4" />
                <span>{tab.label}</span>
                {tab.badge > 0 && <span className="sw-nav-badge">{tab.badge}</span>}
              </button>
            ))}
          </div>
        </div>
      </nav>

      {/* Mobile Tabs — 3 balanced icon+label tabs */}
      <div className="mobile-tabs relative z-20 md:hidden" aria-label="Sections">
        {[
          { id: 'downloader', label: 'Save', icon: 'download', badge: isDesktop && activeQueueCount > 0 ? activeQueueCount : 0 },
          { id: 'history', label: 'History', icon: 'history', badge: 0 },
          { id: 'privacy', label: 'Settings', icon: 'settings', badge: 0 }
        ].map((tab) => (
          <button key={tab.id} type="button" onClick={() => navigateToTab(tab.id)} className={`inline-flex items-center justify-center gap-1.5 ${activeTab === tab.id ? 'is-active' : ''}`} aria-current={activeTab === tab.id ? 'page' : undefined}>
            <PhIcon name={tab.icon} className="w-4 h-4" />
            <span>{tab.label}</span>
            {tab.badge > 0 && <span className="sw-nav-badge">{tab.badge}</span>}
          </button>
        ))}
      </div>

      {/* Hero */}
      {activeTab === 'downloader' && (
        <div className="app-hero relative z-10 w-full px-4 sm:px-6 lg:px-10 xl:px-12 pt-7 md:pt-10 pb-5 md:pb-7">
          <div className="sw-shell-inner flex flex-col gap-2">
            <h1 className="text-4xl sm:text-5xl md:text-6xl font-bold tracking-tight text-white leading-tight">
              Keep the <em>good stuff.</em>
            </h1>
            <p className="text-sm sm:text-base text-zinc-400 max-w-xl">
              {isDesktop ? 'Drop one link or a whole list — auto-detected on your device.' : 'Paste a link. Preview it. Save straight to your device.'}
            </p>
          </div>
        </div>
      )}

      {/* Main Workspace */}
      <main ref={mainContentRef} className="relative z-10 paper-dark-texture border-t border-white/10 pt-5 md:pt-7 pb-14 md:pb-20 px-4 sm:px-6 lg:px-10 xl:px-12 flex-1 scroll-mt-12 w-full">
        <div key={`tab-${activeTab}`} className="sw-shell-inner w-full tab-page-transition flex flex-col gap-5">

          {/* UNIFIED SMART SAVE PAGE */}
          {activeTab === 'downloader' && (
            <>
              <RigCard>
                {/* Top Strip: Status dot + Supported toggle + detected badge */}
                <div className="flex flex-wrap items-center justify-between gap-2.5 mb-4">
                  <div className="flex items-center gap-2.5">
                    <span className={`sw-status-pill is-${engineStatus.state}`} role="status" aria-live="polite">
                      <span className="sw-status-dot"></span>
                      <span>
                        {engineStatus.state === 'ready'
                          ? (engineStatus.platform === 'web' ? 'Web mode' : 'Ready')
                          : engineStatus.state === 'checking' ? 'Starting' : 'Offline'}
                      </span>
                    </span>
                    <button
                      type="button"
                      onClick={() => setShowSupported((open) => !open)}
                      className={`sw-chip-btn ${showSupported ? 'is-active' : ''}`}
                      aria-expanded={showSupported}
                    >
                      <PhIcon name="info" className="w-3.5 h-3.5" />
                      <span>Supported</span>
                      <PhIcon name={showSupported ? 'caretUp' : 'caretDown'} className="w-3 h-3" />
                    </button>
                  </div>

                  {platformInfo && !isMultiLink && (
                    <span className={`sw-detected-pill ${platformInfo.isUnavailable ? 'is-warn' : ''}`}>
                      <PlatformIcon name={platformInfo.icon} className="w-3.5 h-3.5" />
                      <span>{platformInfo.name}{platformInfo.isAudioOnly ? ' · Audio' : ''}</span>
                    </span>
                  )}
                  {isMultiLink && (
                    <span className="sw-detected-pill is-multi">
                      <PhIcon name="stack" className="w-3.5 h-3.5" />
                      <span>{inputLines.length} links · Auto</span>
                    </span>
                  )}
                </div>

                {/* First-run welcome (only on fresh desktop installs with empty history) */}
                {isDesktop && !desktopSettings.onboardingCompleted && clientHistory.length === 0 && (
                  <div className="sw-inline-note mb-4 flex-wrap justify-between gap-3">
                    <div className="flex items-start gap-2.5">
                      <PhIcon name="download" className="w-4 h-4 text-[#f28b74] mt-0.5" />
                      <div className="flex flex-col gap-0.5">
                        <span className="text-sm font-medium text-white">Welcome to Savewave</span>
                        <span className="text-xs text-zinc-400">Paste any supported link below. Customize your folder, default format, and speed anytime in Settings.</span>
                      </div>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => navigateToTab('privacy')}
                        className="sw-chip-btn"
                      >
                        Preferences
                      </button>
                      <button
                        type="button"
                        onClick={() => updateDesktopSetting({ onboardingCompleted: true })}
                        className="sw-chip-btn is-active"
                      >
                        Got it
                      </button>
                    </div>
                  </div>
                )}

                {/* Web or error notice only when needed */}
                {engineStatus.platform === 'web' && engineStatus.state === 'ready' && (
                  <div className="sw-inline-note mb-4">
                    <PhIcon name="info" className="w-4 h-4 text-[#f28b74]" />
                    <span>Direct files work here. Full site support lives in the app.</span>
                    <a href={APP_INSTALL_URL} target="_blank" rel="noopener noreferrer">Download</a>
                  </div>
                )}
                {engineStatus.state === 'missing' && engineStatus.platform !== 'web' && (
                  <div className="sw-inline-note is-error mb-4">
                    <PhIcon name="warning" className="w-4 h-4 text-red-400" />
                    <span>{engineStatus.error || 'Local engine unavailable. Restart Savewave.'}</span>
                  </div>
                )}

                {/* Visual Logo Grid: Supported Platforms */}
                {showSupported && (
                  <div className="sw-supported-grid mb-5 state-reveal-transition">
                    {supportedList.map((item) => (
                      <div key={item.key} className="sw-supported-tile">
                        <div className="sw-supported-icon">
                          <PlatformIcon name={item.key} className="w-5 h-5" />
                        </div>
                        <div className="min-w-0">
                          <div className="sw-supported-name">{item.label}</div>
                          <div className="sw-supported-tag">{item.tag}</div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}

                {/* Smart Auto-Transforming Input Form */}
                <form onSubmit={handleSubmit}>
                  <div className={`sw-smart-input ${isMultiLink ? 'is-multi' : ''}`}>
                    {!isMultiLink && (
                      <div className="sw-input-lead" aria-hidden="true">
                        {platformInfo ? <PlatformIcon name={platformInfo.icon} className="w-5 h-5" /> : <PhIcon name="link" className="w-5 h-5 text-zinc-500" />}
                      </div>
                    )}

                    <textarea
                      ref={textareaRef}
                      rows={1}
                      value={inputText}
                      onChange={(e) => handleInputChange(e.target.value)}
                      onKeyDown={handleInputKeyDown}
                      placeholder={isDesktop ? 'Paste a link — or multiple lines to queue together' : 'Paste a link'}
                      aria-label="Media or download links"
                      spellCheck="false"
                      autoCapitalize="none"
                      autoCorrect="off"
                      className="sw-smart-textarea"
                    />

                    <div className="sw-input-tools">
                      {!inputText ? (
                        <button type="button" onClick={handleClipboardPaste} className="sw-icon-btn" title="Paste" aria-label="Paste from clipboard">
                          <PhIcon name="paste" className="w-4 h-4" />
                        </button>
                      ) : (
                        <button type="button" onClick={clearInput} className="sw-icon-btn" title="Clear" aria-label="Clear input">
                          <PhIcon name="x" className="w-4 h-4" />
                        </button>
                      )}

                      {!isMultiLink && isDesktop && platformInfo?.key === 'WEB' && (
                        <button
                          type="button"
                          onClick={handleScanPageLinks}
                          disabled={scanningPage || queueBusy || loading}
                          className="sw-chip-btn"
                          title="Scan webpage for downloadable files, archives, docs, and media links"
                        >
                          <PhIcon name="globe" className="w-3.5 h-3.5" />
                          <span>{scanningPage ? 'Scanning…' : 'Scan page'}</span>
                        </button>
                      )}

                      {!isMultiLink && (
                        <RigButton
                          variant="red"
                          type="submit"
                          disabled={primaryBtnDisabled}
                          className="sw-submit-btn"
                          title={platformInfo?.isQueueOnly ? 'Download' : 'Preview'}
                        >
                          {loading || queueBusy
                            ? <div className="rig-spinner"></div>
                            : platformInfo?.isQueueOnly
                              ? <><PhIcon name="download" className="w-4 h-4" /><span>Download</span></>
                              : <><PhIcon name="search" className="w-4 h-4" /><span>Preview</span></>}
                        </RigButton>
                      )}
                    </div>
                  </div>

                  {/* Multi-link auto-transformed summary bar (NO Video/Audio toggle!) */}
                  {isMultiLink && (
                    <div className="sw-multi-bar mt-3 state-reveal-transition">
                      <div className="sw-multi-chips">
                        {multiSummary.map((entry) => (
                          <span key={entry.key} className="sw-multi-chip">
                            <PlatformIcon name={entry.icon} className="w-3.5 h-3.5" />
                            <span>{entry.name}</span>
                            <strong>{entry.count}</strong>
                          </span>
                        ))}
                      </div>
                      <RigButton variant="red" type="submit" disabled={primaryBtnDisabled} className="sw-submit-btn shrink-0">
                        {queueBusy
                          ? <div className="rig-spinner"></div>
                          : <><PhIcon name="stack" className="w-4 h-4" /><span>Download {inputLines.length}</span></>}
                      </RigButton>
                    </div>
                  )}
                </form>

                {loading && (
                  <div className="slim-progress mt-3" role="progressbar" aria-label="Loading preview" aria-valuemin="0" aria-valuemax="100" aria-valuenow={Math.round(resolveProgress)}>
                    <span style={{ width: `${resolveProgress}%` }}></span>
                  </div>
                )}

                {/* Contextual Mode Switch — ONLY shown for single media links that support both Video & Audio */}
                {showModeToggle && (
                  <div className="sw-mode-row mt-4">
                    <div className="sw-mode-switch" role="group" aria-label="Format">
                      <button
                        type="button"
                        onClick={() => handleModeChange('video')}
                        className={`sw-mode-opt ${mode === 'video' ? 'is-active' : ''}`}
                        aria-pressed={mode === 'video'}
                      >
                        <PhIcon name="video" className="w-4 h-4" />
                        <span>Video</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => handleModeChange('audio')}
                        className={`sw-mode-opt ${mode === 'audio' ? 'is-active' : ''}`}
                        aria-pressed={mode === 'audio'}
                      >
                        <PhIcon name="audio" className="w-4 h-4" />
                        <span>Audio</span>
                      </button>
                    </div>
                  </div>
                )}

                {platformInfo?.isUnavailable && !isMultiLink && (
                  <div className="sw-inline-note is-error mt-4">
                    <PhIcon name="warning" className="w-4 h-4 text-[#f28b74]" />
                    <span>Only Instagram Reels are supported right now.</span>
                  </div>
                )}

                {/* Single-Link Preview Card */}
                {mediaInfo && !isMultiLink && (
                  <div className="mt-6 pt-5 border-t border-white/10 state-reveal-transition" aria-live="polite">
                    <div className="media-preview-card bg-[#0d0d0e] border border-white/10 p-4 sm:p-5 flex flex-col md:flex-row gap-4 sm:gap-5 items-center justify-between card-hover-lift">
                      <div className="media-preview-main flex items-center gap-4 min-w-0 flex-1">
                        {mediaInfo.thumbnail ? (
                          <img src={mediaInfo.thumbnail} className="media-preview-art w-20 h-20 object-cover border border-white/15 squircle-logo shrink-0" alt="" width="80" height="80" loading="lazy" decoding="async" />
                        ) : (
                          <div className="media-preview-art w-20 h-20 bg-white/[0.04] border border-white/10 squircle-logo flex items-center justify-center text-zinc-400 shrink-0">
                            <PlatformIcon name={(typeof mediaInfo.platform === 'string' ? mediaInfo.platform : 'DIRECT').toUpperCase()} className="w-7 h-7" />
                          </div>
                        )}

                        <div className="media-preview-copy min-w-0 flex-1">
                          <h3 className="media-preview-title text-base font-bold text-white mb-1">{mediaInfo.title}</h3>
                          <p className="media-preview-creator text-xs text-zinc-400 mb-2">{mediaInfo.creator || mediaInfo.uploader || 'Savewave'}</p>
                          <div className="media-preview-meta flex flex-wrap items-center gap-2 text-xs">
                            <span className="sw-meta-tag"><PlatformIcon name={(typeof mediaInfo.platform === 'string' ? mediaInfo.platform : 'DIRECT').toUpperCase()} className="w-3.5 h-3.5" /><span>{typeof mediaInfo.platform === 'string' ? mediaInfo.platform.toUpperCase() : 'MEDIA'}</span></span>
                            <span className="sw-meta-tag"><PhIcon name={(mediaInfo.type || mode) === 'audio' ? 'audio' : 'video'} className="w-3.5 h-3.5" /><span>{(mediaInfo.type || mode).toUpperCase()}</span></span>
                            {Number.isFinite(mediaInfo.duration) && mediaInfo.duration > 0 && (
                              <span className="sw-meta-tag">{`${Math.floor(mediaInfo.duration / 60)}:${String(Math.round(mediaInfo.duration % 60)).padStart(2, '0')}`}</span>
                            )}
                            <span className="text-[#f28b74] font-medium">{mediaInfo.qualityLabel || 'Best quality'}</span>
                          </div>
                        </div>
                      </div>

                      <div className="media-preview-action w-full md:w-auto shrink-0">
                        <RigButton variant="red" disabled={downloading || updatingYtDlp} className="w-full md:w-auto py-3.5 px-7" onClick={startNativeDownload}>
                          <PhIcon name="download" className="w-4 h-4" />
                          <span>{downloading ? `${Math.round(downloadProgress)}%` : 'Save'}</span>
                        </RigButton>
                        {downloading && (
                          <>
                            <div className="slim-progress mt-2" role="progressbar" aria-label="Saving media" aria-valuemin="0" aria-valuemax="100" aria-valuenow={Math.round(downloadProgress)}>
                              <span style={{ width: `${downloadProgress}%` }}></span>
                            </div>
                            {(downloadMeta.speed || downloadMeta.eta) && (
                              <div className="text-[11px] text-zinc-400 mt-1 text-center">
                                {downloadMeta.speed || ''}{downloadMeta.speed && downloadMeta.eta ? ' · ' : ''}{downloadMeta.eta || ''}
                              </div>
                            )}
                            {activeJobId && <button type="button" className="download-cancel" onClick={cancelDownload}>Cancel</button>}
                          </>
                        )}
                      </div>
                    </div>
                  </div>
                )}

                {/* Subtle quick footer bar inside Save card on Desktop when queue is empty */}
                {isDesktop && queueData.items.length === 0 && (
                  <div className="sw-idle-strip mt-5 pt-4 border-t border-white/[0.08]">
                    <div className="flex items-center gap-2 text-xs text-zinc-500">
                      <PhIcon name="lightning" className="w-3.5 h-3.5 text-zinc-400" />
                      <span>Up to {queueData.maxConcurrent || 2} at once · Pause &amp; resume anytime</span>
                    </div>
                    <button
                      type="button"
                      onClick={() => engineRef.current?.openDownloadsFolder?.().catch(() => {})}
                      className="sw-chip-btn"
                      title="Open Downloads folder"
                    >
                      <PhIcon name="folder" className="w-3.5 h-3.5" />
                      <span>Folder</span>
                    </button>
                  </div>
                )}
              </RigCard>

              {/* UNIFIED ACTIVE & RECENT DOWNLOADS LIST (DESKTOP) */}
              {isDesktop && queueData.items.length > 0 && (
                <RigCard className="state-reveal-transition">
                  <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
                    <div className="flex items-center gap-2.5">
                      <PhIcon name="download" className="w-4 h-4 text-[#f28b74]" />
                      <h2 className="text-sm font-bold text-white tracking-tight">Downloads</h2>
                      <span className="sw-count-badge">{activeQueueCount > 0 ? `${activeQueueCount} active` : `${queueData.items.length}`}</span>
                    </div>
                    <div className="flex items-center gap-2">
                      {hasClearableQueue && (
                        <button type="button" onClick={() => runQueueAction('clear')} className="sw-chip-btn" title="Clear finished downloads" aria-label="Clear finished downloads">
                          <PhIcon name="trash" className="w-3.5 h-3.5" />
                          <span>Clear done</span>
                        </button>
                      )}
                      <button type="button" onClick={() => engineRef.current?.openDownloadsFolder?.().catch(() => {})} className="sw-chip-btn" title="Open Downloads folder" aria-label="Open Downloads folder">
                        <PhIcon name="folder" className="w-3.5 h-3.5" />
                        <span>Folder</span>
                      </button>
                    </div>
                  </div>

                  <div className="flex flex-col gap-2.5">
                    {queueData.items.map((item) => {
                      const info = classifyLink(item.url, true);
                      const hasPct = Number.isFinite(item.percent) && item.percent > 0;
                      const pct = Number.isFinite(item.percent) ? Math.round(item.percent) : 0;
                      const dlLabel = formatBytes(item.downloadedBytes);
                      const totLabel = formatBytes(item.totalBytes);
                      const isIndeterminate = item.state === 'active' && !hasPct && !dlLabel;

                      const statusMeta = item.state === 'done'
                        ? { icon: 'checkCircle', label: 'Done', cls: 'is-done' }
                        : item.state === 'active'
                          ? { icon: 'download', label: isIndeterminate ? 'Starting…' : 'Downloading', cls: 'is-active' }
                          : item.state === 'verifying'
                            ? { icon: 'checkCircle', label: 'Finishing…', cls: 'is-active' }
                            : item.state === 'paused'
                              ? { icon: 'pause', label: 'Paused', cls: 'is-paused' }
                              : item.state === 'error'
                                ? { icon: 'warning', label: 'Failed', cls: 'is-error' }
                                : { icon: 'hourglass', label: 'Waiting', cls: 'is-waiting' };

                      const engineIcon = item.engine === 'direct' ? 'lightning' : item.engine === 'aria2' ? 'magnet' : (item.mode === 'audio' ? 'audio' : 'video');

                      return (
                        <div key={item.id} className={`sw-dl-row is-${item.state}`}>
                          <div className={`sw-dl-badge is-${item.engine}`}>
                            <PlatformIcon name={info?.icon || 'DIRECT'} className="w-5 h-5" />
                          </div>

                          <div className="min-w-0 flex-1">
                            <div className="flex items-center justify-between gap-2">
                              <h4 className="sw-dl-title truncate">{item.title}</h4>
                              <div className="flex items-center gap-1 shrink-0">
                                {(item.state === 'active' || item.state === 'queued') && (
                                  <button type="button" onClick={() => runQueueAction('pause', item.id)} className="sw-action-icon" title="Pause" aria-label={`Pause ${item.title}`}>
                                    <PhIcon name="pause" className="w-4 h-4" />
                                  </button>
                                )}
                                {item.state === 'paused' && (
                                  <button type="button" onClick={() => runQueueAction('resume', item.id)} className="sw-action-icon is-accent" title="Resume" aria-label={`Resume ${item.title}`}>
                                    <PhIcon name="play" className="w-4 h-4" />
                                  </button>
                                )}
                                {(item.state === 'error' || item.state === 'cancelled') && (
                                  <button type="button" onClick={() => runQueueAction('retry', item.id)} className="sw-action-icon is-accent" title="Retry" aria-label={`Retry ${item.title}`}>
                                    <PhIcon name="retry" className="w-4 h-4" />
                                  </button>
                                )}
                                <button type="button" onClick={() => runQueueAction('remove', item.id)} className="sw-action-icon is-danger" title="Remove" aria-label={`Remove ${item.title}`}>
                                  <PhIcon name="x" className="w-4 h-4" />
                                </button>
                              </div>
                            </div>

                            <div className="sw-dl-meta">
                              <span className={`sw-dl-state ${statusMeta.cls}`}>
                                <PhIcon name={statusMeta.icon} className="w-3.5 h-3.5" />
                                <span>{statusMeta.label}</span>
                              </span>
                              <span className="sw-dl-kind" title={item.engine === 'direct' ? 'Direct' : item.engine === 'aria2' ? 'Torrent' : item.mode}>
                                <PhIcon name={engineIcon} className="w-3 h-3" />
                              </span>
                              {hasPct && (item.state === 'active' || item.state === 'paused') && <span className="tabular-nums">{pct}%</span>}
                              {(dlLabel || totLabel) && (
                                <span className="tabular-nums">{dlLabel || '0 B'}{totLabel ? ` / ${totLabel}` : ''}</span>
                              )}
                              {item.speed && <span className="tabular-nums text-zinc-300">{item.speed}</span>}
                              {item.eta && <span className="tabular-nums">{item.eta}</span>}
                            </div>

                            {(item.state === 'active' || item.state === 'paused' || item.state === 'verifying') && (
                              <div className={`sw-dl-bar ${statusMeta.cls} ${isIndeterminate ? 'is-indeterminate' : ''}`} role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow={pct}>
                                <span style={isIndeterminate ? undefined : { width: `${Math.max(pct, item.state === 'verifying' ? 96 : 2)}%` }}></span>
                              </div>
                            )}

                            {item.errorMessage && (
                              <p className="text-xs text-red-400 mt-1.5">{item.errorMessage}</p>
                            )}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </RigCard>
              )}
            </>
          )}

          {/* HISTORY */}
          {activeTab === 'history' && (
            <RigCard>
              <div className="flex flex-wrap justify-between items-center gap-3 mb-5">
                <div className="flex items-center gap-2.5">
                  <PhIcon name="history" className="w-4 h-4 text-[#f28b74]" />
                  <div>
                    <h2 className="text-sm font-bold text-white leading-tight">History</h2>
                    <small className="text-xs text-zinc-500">Stored locally · Never synced</small>
                  </div>
                </div>
                {clientHistory.length > 0 && (
                  <button type="button" onClick={clearLocalHistory} className="sw-chip-btn" title="Clear local history">
                    <PhIcon name="trash" className="w-3.5 h-3.5" />
                    <span>Clear</span>
                  </button>
                )}
              </div>

              {clientHistory.length === 0 ? (
                <div className="sw-empty-state">
                  <PhIcon name="history" className="w-7 h-7 text-zinc-600" />
                  <span>Nothing saved yet.</span>
                </div>
              ) : (
                <div className="history-list flex flex-col gap-2.5">
                  {clientHistory.slice(0, visibleHistoryCount).map((item, i) => {
                    const iconKey = typeof item.platform === 'string' ? item.platform.toUpperCase() : 'DIRECT';
                    return (
                      <div key={item.id || `${item.timestamp}-${i}`} className="sw-dl-row">
                        <div className="sw-dl-badge">
                          <PlatformIcon name={iconKey} className="w-5 h-5" />
                        </div>
                        <div className="min-w-0 flex-1">
                          <h4 className="sw-dl-title truncate">{item.title}</h4>
                          <div className="sw-dl-meta">
                            <span>{item.uploader || item.platform || 'Unknown'}</span>
                            <span>·</span>
                            <PhIcon name={(item.mode || item.mediaType) === 'audio' ? 'audio' : 'video'} className="w-3 h-3" />
                            <span>·</span>
                            <span>{item.timestamp ? new Date(item.timestamp).toLocaleString() : '—'}</span>
                          </div>
                        </div>
                        <span className="sw-dl-state is-done shrink-0">
                          <PhIcon name="checkCircle" className="w-4 h-4" />
                        </span>
                      </div>
                    );
                  })}
                  {visibleHistoryCount < clientHistory.length && (
                    <RigButton variant="outline" className="self-center mt-2 py-2.5 px-5" onClick={() => setVisibleHistoryCount((count) => Math.min(count + HISTORY_PAGE_SIZE, clientHistory.length))}>
                      <PhIcon name="arrowDown" className="w-4 h-4" />
                      <span>More ({clientHistory.length - visibleHistoryCount})</span>
                    </RigButton>
                  )}
                </div>
              )}
            </RigCard>
          )}

          {/* SETTINGS */}
          {activeTab === 'privacy' && (
            <RigCard>
              <div className="privacy-heading">
                <h2>Your space. <em>Your media.</em></h2>
                <p>Private by design.</p>
              </div>
              <div className="privacy-grid">
                <div className="privacy-card">
                  <div className="flex items-center gap-2 mb-1.5 text-[#f28b74]"><PhIcon name="device" className="w-4 h-4" /><h3 className="!m-0">On your device</h3></div>
                  <p>Processing and history stay local.</p>
                </div>
                <div className="privacy-card">
                  <div className="flex items-center gap-2 mb-1.5 text-[#f28b74]"><PhIcon name="noAccount" className="w-4 h-4" /><h3 className="!m-0">No account</h3></div>
                  <p>No sign-up and no cloud uploads.</p>
                </div>
                <div className="privacy-card">
                  <div className="flex items-center gap-2 mb-1.5 text-[#f28b74]"><PhIcon name="wifi" className="w-4 h-4" /><h3 className="!m-0">Direct connections</h3></div>
                  <p>Requests go straight to source sites.</p>
                </div>
                <div className="privacy-card">
                  <div className="flex items-center gap-2 mb-1.5 text-[#f28b74]"><PhIcon name="shield" className="w-4 h-4" /><h3 className="!m-0">Verified updates</h3></div>
                  <p>Signed releases install safely in place.</p>
                </div>
              </div>

              {isDesktop && (
                <div className="mt-6 rounded-2xl border border-white/10 bg-white/[0.02] p-4 sm:p-5 flex flex-col gap-4">
                  <div className="flex items-center justify-between gap-3">
                    <div>
                      <h3 className="text-sm font-semibold text-white flex items-center gap-2">
                        <PhIcon name="settings" className="w-4 h-4 text-[#f28b74]" />
                        <span>Save preferences</span>
                      </h3>
                      <p className="text-xs text-zinc-400 mt-0.5">Simple defaults for every download.</p>
                    </div>
                  </div>

                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div className="flex flex-col gap-1.5 md:col-span-2">
                      <label className="text-xs font-medium text-zinc-300" htmlFor="sw-download-dir">Download folder</label>
                      <div className="flex flex-wrap sm:flex-nowrap items-center gap-2">
                        <input
                          id="sw-download-dir"
                          type="text"
                          value={downloadDirInput}
                          onChange={(e) => setDownloadDirInput(e.target.value)}
                          placeholder="Default system Downloads folder"
                          className="flex-1 min-w-[200px] h-9 px-3 rounded-lg bg-black/30 border border-white/10 text-xs text-zinc-100 placeholder:text-zinc-500 focus:outline-none focus:border-[#e03d27]/60"
                        />
                        <button
                          type="button"
                          onClick={() => updateDesktopSetting({ downloadDir: downloadDirInput.trim() || null })}
                          className="sw-chip-btn is-active h-9 px-3"
                        >
                          Save
                        </button>
                        <button
                          type="button"
                          onClick={() => { setDownloadDirInput(''); updateDesktopSetting({ downloadDir: null }); }}
                          className="sw-chip-btn h-9 px-3"
                          disabled={!desktopSettings.downloadDir && !downloadDirInput}
                        >
                          Default
                        </button>
                        <button
                          type="button"
                          onClick={() => engineRef.current?.openDownloadsFolder?.().catch(() => {})}
                          className="sw-chip-btn h-9 px-3"
                        >
                          <PhIcon name="folder" className="w-3.5 h-3.5" />
                          <span>Open</span>
                        </button>
                      </div>
                    </div>

                    <div className="flex flex-col gap-1.5">
                      <span className="text-xs font-medium text-zinc-300">Default format</span>
                      <div className="flex items-center gap-2">
                        {['video', 'audio'].map((m) => (
                          <button
                            key={m}
                            type="button"
                            onClick={() => { setMode(m); updateDesktopSetting({ defaultMode: m }); }}
                            className={`sw-chip-btn flex-1 justify-center h-9 ${desktopSettings.defaultMode === m ? 'is-active' : ''}`}
                          >
                            <PhIcon name={m === 'audio' ? 'audio' : 'video'} className="w-3.5 h-3.5" />
                            <span>{m === 'audio' ? 'Audio' : 'Video'}</span>
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="flex flex-col gap-1.5">
                      <span className="text-xs font-medium text-zinc-300">Parallel fragments</span>
                      <div className="flex items-center gap-2">
                        {[2, 4, 8, 16].map((n) => (
                          <button
                            key={n}
                            type="button"
                            onClick={() => updateDesktopSetting({ concurrentFragments: n })}
                            className={`sw-chip-btn flex-1 justify-center h-9 ${(desktopSettings.concurrentFragments || 4) === n ? 'is-active' : ''}`}
                          >
                            {n}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="flex flex-col gap-1.5">
                      <span className="text-xs font-medium text-zinc-300">History limit</span>
                      <div className="flex items-center gap-2">
                        {[50, 100, 250].map((n) => (
                          <button
                            key={n}
                            type="button"
                            onClick={() => updateDesktopSetting({ maxHistoryItems: n })}
                            className={`sw-chip-btn flex-1 justify-center h-9 ${(desktopSettings.maxHistoryItems || 100) === n ? 'is-active' : ''}`}
                          >
                            {n}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="flex flex-col gap-1.5">
                      <span className="text-xs font-medium text-zinc-300">Torrent engine (aria2)</span>
                      <div className="flex items-center justify-between gap-2 h-9 px-3 rounded-lg bg-black/25 border border-white/10 text-xs">
                        <span className={engineStatus.aria2Available ? 'text-emerald-300' : 'text-zinc-400'}>
                          {engineStatus.aria2Available
                            ? `Ready${engineStatus.aria2Version ? ` · v${engineStatus.aria2Version}` : ''}`
                            : 'Optional · not installed'}
                        </span>
                        {!engineStatus.aria2Available && (
                          <button
                            type="button"
                            onClick={() => {
                              navigator.clipboard?.writeText('winget install aria2.aria2').then(() => {
                                setAria2Copied(true);
                                setTimeout(() => setAria2Copied(false), 2000);
                              }).catch(() => {});
                            }}
                            className="text-[#f28b74] hover:text-white font-medium cursor-pointer"
                          >
                            {aria2Copied ? 'Copied!' : 'Copy winget cmd'}
                          </button>
                        )}
                      </div>
                    </div>
                  </div>
                </div>
              )}

              <div className="app-maintenance mt-6 flex flex-col gap-4">
                <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
                  <div>
                    <h3 className="flex items-center gap-2"><PhIcon name="refresh" className="w-4 h-4 text-[#f28b74]" /><span>Updates</span></h3>
                    <p>
                      Savewave v{appVersion}
                      {engineStatus.engineVersion ? ` · Engine ${engineStatus.engineVersion}` : ''}
                      {installingUpdate && updateProgress ? ` · ${updateProgress.stage.toUpperCase()} ${updateProgress.percent}%` : ''}
                      {!installingUpdate && updateError ? ` · ${updateError}` : ''}
                      {!installingUpdate && !updateError && updateStatusText ? ` · ${updateStatusText}` : ''}
                    </p>
                    {isDesktop && (
                      <small className="text-xs text-zinc-500 block mt-1">
                        Checks quietly in the background — only notifies when an update is ready
                      </small>
                    )}
                  </div>
                  <RigButton variant="red" disabled={updatingYtDlp || installingUpdate || loading || downloading} onClick={async () => {
                    if (updateCheckInFlightRef.current || updatingYtDlp || installingUpdate) return;
                    if (Date.now() - lastUpdateCheckAtRef.current < 2500) return;
                    lastUpdateCheckAtRef.current = Date.now();
                    updateCheckInFlightRef.current = true;
                    setUpdatingYtDlp(true);
                    setUpdateError(null);
                    setUpdateStatusText('');
                    try {
                      const engine = engineRef.current;
                      if (engine.getPlatform() === 'desktop' && engine.checkForUpdate) {
                        const appCheck = engine.checkForUpdate();
                        const engineCheck = engineStatus.state === 'ready'
                          ? engine.updateYtDlp() : Promise.resolve('skipped');
                        const [appResult] = await Promise.allSettled([appCheck, engineCheck]);
                        await checkEngine(true);
                        const info = appResult.status === 'fulfilled' ? appResult.value : null;
                        if (info) setUpdateInfo(info);
                        if (info?.updateAvailable && info.downloadUrl && desktopSettings.autoUpdate) {
                          setInstallingUpdate(true);
                          await engine.downloadAndInstallUpdate(info);
                          return;
                        }
                        if (info?.updateAvailable) {
                          setModalConfig({
                            isOpen: true,
                            title: `SAVEWAVE ${info.latestVersion}`,
                            message: info.notes || 'A new version of Savewave is ready.',
                            primaryAction: {
                              label: 'INSTALL',
                              onClick: () => {
                                closeModal();
                                engine.downloadAndInstallUpdate(info).catch(() => window.SavewaveCore.openExternal(info.downloadUrl || info.releaseUrl));
                              }
                            },
                            secondaryAction: { label: 'NOTES', onClick: () => window.SavewaveCore.openExternal(info.releaseUrl) }
                          });
                        } else if (info) {
                          setUpdateStatusText('Up to date');
                        } else {
                          setUpdateError('Could not check right now');
                        }
                        return;
                      }
                      const appCheck = engine.getReleaseInfo();
                      const [appResult] = await Promise.allSettled([appCheck]);
                      const release = appResult.status === 'fulfilled' ? appResult.value : null;
                      if (release?.updateAvailable) {
                        setModalConfig({
                          isOpen: true,
                          title: `SAVEWAVE ${release.version}`,
                          message: release.summary || 'A new version of Savewave is ready.',
                          primaryAction: { label: 'DOWNLOAD', onClick: () => window.SavewaveCore.openExternal(release.downloadUrl) },
                          secondaryAction: null
                        });
                      } else if (release) {
                        setUpdateStatusText('Up to date');
                      } else {
                        setUpdateError('Could not check right now');
                      }
                    } catch (err) {
                      setInstallingUpdate(false);
                      setUpdateProgress(null);
                      const msg = err?.message || 'Could not check right now';
                      setUpdateError(msg);
                    } finally { updateCheckInFlightRef.current = false; setUpdatingYtDlp(false); }
                  }}>
                    <PhIcon name={installingUpdate ? 'download' : 'refresh'} className={`w-4 h-4 ${updatingYtDlp ? 'animate-spin' : ''}`} />
                    <span>{installingUpdate ? `${updateProgress?.percent || 0}%` : updatingYtDlp ? 'Checking…' : updateInfo?.updateAvailable ? `Install v${updateInfo.latestVersion}` : 'Check updates'}</span>
                  </RigButton>
                </div>

                {isDesktop && (
                  <div className="flex items-center justify-between gap-4 pt-3 border-t border-white/10 text-xs text-zinc-300">
                    <div>
                      <span className="font-medium text-zinc-100 block">Automatic silent updates</span>
                      <span className="text-[11px] text-zinc-500">Downloads and installs verified releases quietly</span>
                    </div>
                    <button
                      type="button"
                      role="switch"
                      aria-checked={Boolean(desktopSettings.autoUpdate)}
                      aria-label="Automatic silent updates"
                      onClick={() => updateDesktopSetting({ autoUpdate: !desktopSettings.autoUpdate })}
                      className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full border transition-colors cursor-pointer ${desktopSettings.autoUpdate ? 'bg-[#e03d27] border-[#e03d27]' : 'bg-white/10 border-white/15'}`}
                    >
                      <span className={`inline-block h-4 w-4 rounded-full bg-white shadow transition-transform ${desktopSettings.autoUpdate ? 'translate-x-6' : 'translate-x-1'}`} />
                    </button>
                  </div>
                )}

                <div className="flex items-center justify-between gap-3 pt-3 border-t border-white/10">
                  <button
                    type="button"
                    onClick={() => window.SavewaveCore.openExternal('https://kuberbassi.com')}
                    title="kuberbassi.com"
                    className="inline-flex items-center gap-1.5 text-xs text-zinc-400 hover:text-white transition-colors cursor-pointer"
                  >
                    <PhIcon name="copyright" className="w-3.5 h-3.5 opacity-80" />
                    <span>Kuber Bassi</span>
                  </button>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => window.SavewaveCore.openExternal('https://savewave.kuberbassi.com/')}
                      aria-label="Savewave website"
                      title="savewave.kuberbassi.com"
                      className="sw-action-icon"
                    >
                      <PhIcon name="globe" className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => window.SavewaveCore.openExternal('https://github.com/kuberbassi/savewave')}
                      aria-label="Savewave on GitHub"
                      title="GitHub"
                      className="sw-action-icon"
                    >
                      <PhIcon name="github" className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => window.SavewaveCore.openExternal('mailto:me@kuberbassi.com')}
                      aria-label="Email me@kuberbassi.com"
                      title="me@kuberbassi.com"
                      className="sw-action-icon"
                    >
                      <PhIcon name="mail" className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              </div>
            </RigCard>
          )}

        </div>
      </main>

      <div className="app-wordmark"><button type="button" onClick={() => window.SavewaveCore.openExternal('https://savewave.kuberbassi.com/')} aria-label="Open Savewave website">SAVEWAVE</button></div>
    </div>
  );
};

const root = ReactDOM.createRoot(document.getElementById('root'));
root.render(<SavewaveApp />);
requestAnimationFrame(() => document.documentElement.classList.add('app-mounted'));
