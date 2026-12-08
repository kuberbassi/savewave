import Lenis from 'lenis';
import { animate, inView, stagger } from 'motion';

requestAnimationFrame(() => {
  const reduced = window.matchMedia('(prefers-reduced-motion: reduce)');
  if (reduced.matches) return;
  const lenis = new Lenis({ duration: 1.1, smoothWheel: true });
  function frame(time) { lenis.raf(time); requestAnimationFrame(frame); }
  requestAnimationFrame(frame);
  document.querySelectorAll('a[href^="#"]').forEach(link => link.addEventListener('click', event => {
    const target = document.querySelector(link.getAttribute('href'));
    if (target) { event.preventDefault(); lenis.scrollTo(target); history.replaceState(null, '', link.getAttribute('href')); }
  }));
  if (document.querySelector('.sw-enter')) animate('.sw-enter', { opacity: [0, 1], y: [28, 0] }, { duration: .9, delay: stagger(.1), ease: [0.22, 1, 0.36, 1] });
  inView('.sw-reveal', element => { animate(element, { opacity: [0, 1], y: [40, 0] }, { duration: .8, ease: [0.22, 1, 0.36, 1] }); }, { amount: .15 });
});
