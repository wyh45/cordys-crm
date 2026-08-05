import { HelpRouteEnum } from '@/enums/routeEnum';

import { DEFAULT_LAYOUT } from '../base';
import type { AppRouteRecordRaw } from '../types';

const help: AppRouteRecordRaw = {
  path: '/help',
  name: HelpRouteEnum.HELP_MANUAL,
  component: DEFAULT_LAYOUT,
  meta: {
    locale: 'menu.help',
    icon: 'iconicon_help_circle',
    hideInMenu: true,
  },
  children: [
    {
      path: 'manual',
      name: HelpRouteEnum.HELP_MANUAL,
      component: () => import('@/views/help/manual.vue'),
      meta: { locale: 'menu.help.manual', hideInMenu: true },
    },
  ],
};

export default help;
