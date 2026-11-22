import { createPinia } from 'pinia';
import { createApp } from 'vue';
import App from './App.vue';
import { createMeridianRouter } from '@/router';
import '@/styles/tailwind.css';

const app = createApp(App);
app.use(createPinia());
app.use(createMeridianRouter());
app.mount('#app');
