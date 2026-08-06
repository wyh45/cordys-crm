import { HelpRouteEnum } from '@/enums/routeEnum';

import { DEFAULT_LAYOUT } from '../base';
import type { AppRouteRecordRaw } from '../types';

const help: AppRouteRecordRaw = {
  path: '/help',
  name: HelpRouteEnum.HELP,
  redirect: '/help/manual',
  component: DEFAULT_LAYOUT,
  meta: {
    locale: 'menu.help',
    icon: 'iconicon_help_circle',
    order: 99,
  },
  children: [
    {
      path: 'manual',
      name: HelpRouteEnum.HELP_MANUAL,
      component: () => import('@/views/help/manual.vue'),
      meta: { locale: 'menu.help.manual' },
    },
  ],
};

export default help;
