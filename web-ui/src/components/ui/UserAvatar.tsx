/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import React from 'react';

interface UserAvatarProps {
  className?: string;
  src?: string;
  alt?: string;
  userInitial?: string;
}

export const UserAvatar: React.FC<UserAvatarProps> = ({
  className = "w-8 h-8",
  src,
  alt = "User Avatar",
  userInitial = "U"
}) => {
  if (src) {
    return (
      <img
        src={src}
        alt={alt}
        className={`rounded-full object-cover border border-slate-300 dark:border-slate-700 shadow-sm ${className}`}
      />
    );
  }

  const initial = userInitial ? userInitial.charAt(0).toUpperCase() : 'U';

  return (
    <div className={`rounded-full bg-gradient-to-tr from-sky-500 to-indigo-600 flex items-center justify-center font-bold text-white shadow-md border border-white/20 shrink-0 ${className}`}>
      <span className="leading-none select-none">{initial}</span>
    </div>
  );
};
